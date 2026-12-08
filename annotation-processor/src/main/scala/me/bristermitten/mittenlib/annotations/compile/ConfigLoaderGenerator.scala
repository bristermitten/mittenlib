package me.bristermitten.mittenlib.annotations.compile

import scala.collection.mutable
import _root_.me.bristermitten.mittenlib.codegen.dsl.BlockBuilder.*
import _root_.me.bristermitten.mittenlib.codegen.dsl.{*, given}
import com.google.inject.{Inject, Provider}
import com.palantir.javapoet.*
import io.toolisticon.aptk.tools.TypeMirrorWrapper
import me.bristermitten.mittenlib.annotations.domain.*
import me.bristermitten.mittenlib.annotations.parser.CustomDeserializers
import me.bristermitten.mittenlib.annotations.util.{
  ConfigStructureAnalysis,
  TypesUtil
}
import me.bristermitten.mittenlib.config.exception.ConfigLoadingErrors
import me.bristermitten.mittenlib.config.{
  DeserializationContext,
  DeserializationFunction
}
import me.bristermitten.mittenlib.util.{Result, Strings}
import org.jspecify.annotations.Nullable

import java.util.{ArrayList as JArrayList}
import javax.lang.model.`type`.TypeMirror
import javax.lang.model.element.Modifier
import javax.lang.model.element.TypeElement
import me.bristermitten.mittenlib.config.tree.DataTree
import me.bristermitten.mittenlib.annotations.compile.deserializer.NonGenericTypeDeserializerGenerator
import scala.jdk.CollectionConverters.*
import scala.collection.immutable.{List => SList}

class ConfigLoaderGenerator @Inject() (
    private val classNameGenerator: ConfigurationClassNameGenerator,
    private val deserializationCodeGenerator: DeserializationCodeGenerator,
    private val customDeserializers: CustomDeserializers,
    private val typesUtil: TypesUtil,
    private val configStructureAnalysis: ConfigStructureAnalysis,
    private val configNameCache: ConfigNameCache,
    private val nonGenericDeserializerGenerator: NonGenericTypeDeserializerGenerator,
    private val fieldNameGenerator: FieldNameGenerator
):

  /** Entry point for generating a [[JavaFile]] for a configuration loader.
    *
    * @param ast
    *   the configuration structure to generate a loader for
    * @return
    *   a [[JavaFile]] containing the generated loader class
    */
  def emit(ast: ConfigStructure): JavaFile =
    val loaderClassName = classNameGenerator.getDeserializerClassName(ast)
    val builder = createLoaderBuilder(ast)
    addChildLoaderClasses(ast, builder)

    JavaFile
      .builder(loaderClassName.packageName(), builder.build())
      .skipJavaLangImports(true)
      .build()

  /** Creates the [[TypeSpec.Builder]] for the loader class, including its
    * annotations, fields, constructor, and deserialization methods.
    *
    * @param ast
    *   the configuration structure
    * @return
    *   a builder for the loader class
    */
  private def createLoaderBuilder(
      ast: ConfigStructure
  ): TypeSpec.Builder =
    val loaderClassName = classNameGenerator.getDeserializerClassName(ast)
    val publicClassName = classNameGenerator.getPublicClassName(ast)

    val builder = TypeSpec
      .classBuilder(loaderClassName.simpleName())
      .addJavadoc(
        """Deserializer implementation for [[$T]].
          |""".stripMargin,
        publicClassName
      )
      .addModifiers(Modifier.PUBLIC)
      .addSuperinterface(
        ParameterizedTypeName.get(
          ClassName.get(classOf[DeserializationFunction[?]]),
          publicClassName
        )
      )

    if (ast.name.enclosingClassName() != null) {
      builder.addModifiers(Modifier.STATIC)
    }

    builder.addAnnotation(GeneratorUtil.generatedAnnotation())

    // Collect fields & constructor dependencies
    addFieldsAndConstructor(ast, builder)

    // Add property deserialization methods
    val daoName = GeneratorUtil.getDaoName(ast, classNameGenerator)

    val deserializeMethods = ast.properties
      .filter(_.constValue.isEmpty)
      .map(property =>
        deserializationCodeGenerator
          .createDeserializeMethodFor(ast.name, ast, property, daoName)
      )
      .toList

    deserializeMethods.foreach(builder.addMethod)

    // Implement apply method
    addApplyMethod(ast, builder, deserializeMethods, daoName)

    builder

  /** Recursively adds nested loader classes for enclosed configuration
    * structures.
    */
  private def addChildLoaderClasses(
      ast: ConfigStructure,
      loaderBuilder: TypeSpec.Builder
  ): Unit =
    for (child <- ast.enclosed) {
      val childLoaderBuilder = createLoaderBuilder(child)
      addChildLoaderClasses(child, childLoaderBuilder)
      loaderBuilder.addType(childLoaderBuilder.build())
    }

  /** Adds fields and a {@@@@@code@Inject} constructor to the loader class for
    * its dependencies.
    */
  private def addFieldsAndConstructor(
      ast: ConfigStructure,
      builder: TypeSpec.Builder
  ): Unit =
    val constructor = MethodSpec
      .constructorBuilder()
      .addJavadoc("Constructs a new deserializer/loader instance.\n")
      .addAnnotation(classOf[Inject])
      .addModifiers(Modifier.PUBLIC)

    // Injected Validator if validation is needed
    if (configStructureAnalysis.needsValidation(ast)) {
      val validatorClassName = classNameGenerator.getValidatorClassName(ast)
      val validatorFieldName = "validator"
      builder.addField(
        FieldSpec
          .builder(
            validatorClassName,
            validatorFieldName,
            Modifier.PRIVATE,
            Modifier.FINAL
          )
          .build()
      )
      constructor.addParameter(validatorClassName, validatorFieldName)
      constructor.addStatement(
        "this.$L = $L",
        validatorFieldName,
        validatorFieldName
      )
    }

    // Referenced Sub-loaders & Non-static Custom Deserializers
    val injected = mutable.LinkedHashMap.empty[TypeName, String]

    ast match {
      case a: ConfigStructure.Atomic =>
        a.parentClass.foreach(p => collectConfigTypes(p, injected))
      case i: ConfigStructure.Intersection =>
        i.roots.foreach(p => collectConfigTypes(p, injected))
      case union: ConfigStructure.Union =>
        for (alternative <- union.alternatives) {
          collectConfigTypes(
            alternative.name,
            injected
          )
        }
    }

    for (property <- ast.properties) {
      collectCustomDeserializers(
        property.typeMirror,
        injected
      )
      collectConfigTypes(
        property.typeMirror,
        injected
      )
    }

    for ((typeName, fieldName) <- injected) {
      builder.addField(
        FieldSpec
          .builder(typeName, fieldName, Modifier.PRIVATE, Modifier.FINAL)
          .build()
      )
      constructor.addParameter(typeName, fieldName)
      constructor.addStatement("this.$L = $L", fieldName, fieldName)
    }

    builder.addMethod(constructor.build())

  /** Collects configuration types that need to be injected as sub-loaders.
    */
  private def collectConfigTypes(
      tpe: TypeMirror,
      injected: mutable.Map[TypeName, String]
  ): Unit =
    if (typesUtil.isConfigType(tpe)) {
      val subLoaderName = classNameGenerator.getDeserializerClassName(tpe)
      val providerType = ParameterizedTypeName.get(
        ClassName.get(classOf[Provider[?]]),
        subLoaderName
      )
      val fieldName = classNameGenerator.getDeserializerProviderFieldName(tpe)
      injected.getOrElseUpdate(providerType, fieldName)
      return
    }

    val wrapped = TypeMirrorWrapper.wrap(tpe)
    if (wrapped.hasTypeArguments) {
      for (arg <- wrapped.getTypeArguments.asScala) {
        collectConfigTypes(arg, injected)
      }
    }

  private def collectConfigTypes(
      className: ClassName,
      injected: mutable.Map[TypeName, String]
  ): Unit = {
    val astOpt = configNameCache.lookupDomain(className)
    if (astOpt.isEmpty) return
    val subLoaderName = classNameGenerator.getDeserializerClassName(astOpt.get)
    val providerType = ParameterizedTypeName.get(
      ClassName.get(classOf[Provider[?]]),
      subLoaderName
    )
    val fieldName = Strings.uncapitalize(
      subLoaderName.simpleName()
    ) + ConfigurationClassNameGenerator.PROVIDER_SUFFIX
    injected.getOrElseUpdate(providerType, fieldName)
  }

  /** Recursively traverses generic type arguments of a property's type to
    * discover non-static custom deserializers that need to be injected into the
    * generated loader.
    */
  private def collectCustomDeserializers(
      tpe: TypeMirror,
      injected: mutable.Map[TypeName, String]
  ): Unit =
    customDeserializers
      .getCustomInfo(tpe)
      .foreach(info => {
        if (!info.isStatic) {
          val deserializerClass = info.deserializerClass
          val fieldName =
            Strings.uncapitalize(deserializerClass.getSimpleName.toString)
          val deserializerClassName = ClassName.get(deserializerClass)
          injected.getOrElseUpdate(deserializerClassName, fieldName)
        }
      })

    val wrapped = TypeMirrorWrapper.wrap(tpe)
    if (wrapped.hasTypeArguments) {
      for (arg <- wrapped.getTypeArguments.asScala) {
        collectCustomDeserializers(arg, injected)
      }
    }

  /** Declares the result of loading one config alternative of a union */
  private def loadAlternative(
      context: StagedExpr[DeserializationContext],
      alternative: ConfigStructure,
      idx: Int
  )(using BlockBuilder): Option[Var[?]] =
    configNameCache.lookupDomain(alternative.name).map { found =>
      val loaderFieldName =
        Strings.uncapitalize(
          classNameGenerator.getDeserializerClassName(found).simpleName()
        ) + ConfigurationClassNameGenerator.PROVIDER_SUFFIX
      declare(
        Types.Result(
          TypeRef.of(
            WildcardTypeName.subtypeOf(
              classNameGenerator.getPublicClassName(alternative)
            )
          )
        ),
        s"var${idx}Res",
        Expr.This.field(loaderFieldName).call("get").call("apply", context)
      )
    }

  private def nestedNewtypes(union: ConfigStructure.Union): SList[TypeElement] =
    union.variants.flatMap {
      case UnionVariant.Newtype(element)                 => SList(element)
      case UnionVariant.Config(c: ConfigStructure.Union) => nestedNewtypes(c)
      case UnionVariant.Config(_)                        => Nil
    }

  /** Before any conversion, offers a scalar to the newtypes of its own type, so
    * that saved text is not reloaded as a number, or the reverse
    */
  private def tryExactScalars(
      context: StagedExpr[DeserializationContext],
      union: ConfigStructure.Union,
      publicClassName: TypeName
  )(using BlockBuilder): Unit =
    for ((newtype, idx) <- nestedNewtypes(union).zipWithIndex) {
      val dataClass = typesUtil.dataKind(newtype.asType()).collect {
        case DataKind.Text =>
          classOf[DataTree.DataTreeLiteral.DataTreeLiteralString]
        case DataKind.Whole =>
          classOf[DataTree.DataTreeLiteral.DataTreeLiteralInt]
        case DataKind.Decimal =>
          classOf[DataTree.DataTreeLiteral.DataTreeLiteralFloat]
        case DataKind.Flag =>
          classOf[DataTree.DataTreeLiteral.DataTreeLiteralBoolean]
      }
      dataClass.foreach { cls =>
        ifThen(context.getData.instanceOf(TypeRef.of(cls))) {
          val result = declare(
            Types.Result(
              TypeRef.of(WildcardTypeName.subtypeOf(ClassName.get(newtype)))
            ),
            s"exact${idx}Res",
            nonGenericDeserializerGenerator.deserializeNewtype(
              context,
              context.getData,
              newtype.asType()
            )
          )
          ifThen(result.call("isSuccess")) {
            return_(result.cast(Types.Result(TypeRef.of(publicClassName))))
          }
        }
      }
    }

  private def lookupTag(
      context: StagedExpr[DeserializationContext],
      key: String
  )(using BlockBuilder): Var[?] =
    declare(
      Types.DataTree,
      "tag",
      context.getData
        .cast(TypeRef.of(classOf[DataTree.DataTreeMap]))
        .call("get", Expr.str(key))
    )

  private def tagString(value: String): Expr[?] =
    Expr.staticCall(Types.DataTree, "string", Expr.str(value))

  private def failWith(error: String, args: Expr[?]*): Expr[?] =
    Expr.staticCall(
      Types.Result,
      "fail",
      Expr.staticCall(TypeRef.of(classOf[ConfigLoadingErrors]), error, args*)
    )

  /** Loads exactly the alternative named by the tag */
  private def dispatchOnTag(
      context: StagedExpr[DeserializationContext],
      tag: UnionTag,
      publicClassName: TypeName
  )(using BlockBuilder): Block[Terminated] =
    val key = fieldNameGenerator.getConfigFieldName(tag.property)
    val expected =
      Expr.staticCall(
        Types.List,
        "of",
        tag.values.map((_, value) => Expr.str(value))*
      )
    ifThen(
      !context.getData.instanceOf(TypeRef.of(classOf[DataTree.DataTreeMap]))
    ) {
      return_(failWith("missingUnionTag", Expr.str(key), expected))
    }
    val actual = lookupTag(context, key)
    ifThen(actual.isNull) {
      return_(failWith("missingUnionTag", Expr.str(key), expected))
    }
    for (((alternative, value), idx) <- tag.values.zipWithIndex) {
      ifThen(tagString(value).call("equals", actual)) {
        loadAlternative(context, alternative, idx).foreach { result =>
          return_(result.cast(Types.Result(TypeRef.of(publicClassName))))
        }
      }
    }
    return_(failWith("unknownUnionTag", Expr.str(key), actual, expected))

  /** A variant loaded on its own may omit its tag, but not contradict it */
  private def checkTag(
      context: StagedExpr[DeserializationContext],
      property: Property,
      value: String,
      publicClassName: TypeName
  )(using BlockBuilder): Unit =
    val key = fieldNameGenerator.getConfigFieldName(property)
    ifThen(
      context.getData.instanceOf(TypeRef.of(classOf[DataTree.DataTreeMap]))
    ) {
      val actual = lookupTag(context, key)
      ifThen(actual.isNotNull && !tagString(value).call("equals", actual)) {
        return_(
          failWith(
            "mismatchedUnionTag",
            Expr.str(key),
            actual,
            Expr.str(value)
          )
        )
      }
    }

  /** Adds the {@@@@@codeapply} method to the loader, which orchestrates the
    * deserialization of all properties.
    */
  private def addApplyMethod(
      ast: ConfigStructure,
      builder: TypeSpec.Builder,
      deserializeMethods: SList[MethodSpec],
      @Nullable daoName: ClassName
  ): Unit =
    val publicClassName = classNameGenerator.getPublicClassName(ast)
    val implClassName = classNameGenerator.translateConfigClassName(ast)

    val applyMethod = MethodSpec
      .methodBuilder("apply")
      .addJavadoc(
        """Deserializes the configuration from the given [[$T]].
          |
          |@param context the context containing the raw data and mapper
          |@return a [[$T]] containing either the successfully deserialized configuration or a failure
          |""".stripMargin,
        classOf[DeserializationContext],
        classOf[Result[?]]
      )
      .addAnnotation(classOf[Override])
      .addAnnotation(
        AnnotationSpec
          .builder(classOf[SuppressWarnings])
          .addMember("value", "$S", "unchecked")
          .build()
      )
      .addModifiers(Modifier.PUBLIC)
      .returns(
        ParameterizedTypeName
          .get(ClassName.get(classOf[Result[?]]), publicClassName)
      )
      .addParameter(classOf[DeserializationContext], "context", Modifier.FINAL)

    val dslBlock = BlockBuilder.buildOpen {
      val context = StagedExpr
        .param[DeserializationContext](Types.DeserializationContext, "context")

      tryCatch(Types.Exception) {
        ast match {
          case union: ConfigStructure.Union if union.tag.isDefined =>
            dispatchOnTag(context, union.tag.get, publicClassName)

          case union: ConfigStructure.Union =>
            val failures = declare(
              Types.List(Types.Exception),
              "failures",
              Expr.new_(TypeRef.of(classOf[JArrayList[?]]))
            )

            def tryVariant(result: Var[?])(using BlockBuilder): Unit = {
              ifThen(result.call("isSuccess")) {
                return_(result.cast(Types.Result(TypeRef.of(publicClassName))))
              }
              statement(
                failures.call("add", result.call("error").call("get"))
              )
            }

            def tryConfig(alternative: ConfigStructure, idx: Int)(using
                BlockBuilder
            ): Unit =
              loadAlternative(context, alternative, idx).foreach(tryVariant)

            tryExactScalars(context, union, publicClassName)

            for ((variant, idx) <- union.variants.zipWithIndex) {
              variant match {
                // a nested union may accept scalars, and guards itself
                case UnionVariant.Config(nested: ConfigStructure.Union) =>
                  tryConfig(nested, idx)
                case UnionVariant.Config(alternative) =>
                  ifThen(
                    context.getData.instanceOf(
                      TypeRef.of(classOf[DataTree.DataTreeMap])
                    )
                  ) {
                    tryConfig(alternative, idx)
                  }
                  ifThen(
                    !context.getData.instanceOf(
                      TypeRef.of(classOf[DataTree.DataTreeMap])
                    )
                  ) {
                    statement(
                      failures.call(
                        "add",
                        Expr.staticCall(
                          TypeRef.of(classOf[ConfigLoadingErrors]),
                          "unionAlternativeNeedsMap",
                          Expr.str(alternative.name.simpleName()),
                          context.getData
                        )
                      )
                    )
                  }
                case UnionVariant.Newtype(newtype) =>
                  tryVariant(
                    declare(
                      Types.Result(
                        TypeRef.of(
                          WildcardTypeName.subtypeOf(ClassName.get(newtype))
                        )
                      ),
                      s"newtype${idx}Res",
                      nonGenericDeserializerGenerator.deserializeNewtype(
                        context,
                        context.getData,
                        newtype.asType()
                      )
                    )
                  )
              }
            }
            return_(
              Expr.staticCall(
                Types.Result,
                "fail",
                Expr.staticCall(
                  TypeRef.of(classOf[ConfigLoadingErrors]),
                  "noUnionMatch",
                  failures
                )
              )
            )

          case _ =>
            val hasAnyDefault =
              ast.properties
                .exists(configStructureAnalysis.hasDefaultOrIsInitializable)
            val daoVarOpt = if (hasAnyDefault && daoName != null) {
              Some(
                declare(
                  TypeRef.of(daoName),
                  "dao",
                  Expr.new_(TypeRef.of(daoName))
                )
              )
            } else {
              None
            }

            val constructorVars = mutable.ListBuffer.empty[Var[?]]
            val superClass = ast match {
              case a: ConfigStructure.Atomic => a.parentClass
              case _                         => None
            }

            var i = 0
            if (superClass.isDefined) {
              val parentType = superClass.get
              val varName = s"var$i"
              i += 1

              val astOpt = configNameCache.lookupDomain(parentType)
              if (astOpt.isDefined) {
                val superLoaderFieldName =
                  Strings.uncapitalize(
                    classNameGenerator
                      .getDeserializerClassName(astOpt.get)
                      .simpleName()
                  ) + ConfigurationClassNameGenerator.PROVIDER_SUFFIX
                val superPublicType =
                  classNameGenerator.getPublicClassName(astOpt.get)

                val varRes = declare(
                  Types.Result(TypeRef.of(superPublicType)),
                  s"${varName}Res",
                  Expr.This
                    .field(superLoaderFieldName)
                    .call("get")
                    .call("apply", context)
                )

                ifThen(varRes.call("isFailure")) {
                  return_(
                    varRes.cast(Types.Result(TypeRef.of(publicClassName)))
                  )
                }

                val parentVar = declare(
                  TypeRef.of(superPublicType),
                  varName,
                  varRes.call("getOrThrow")
                )
                constructorVars += parentVar
              }
            }

            for (property <- ast.properties; value <- property.constValue) {
              checkTag(context, property, value, publicClassName)
            }

            for (
              (property, idx) <- ast.properties
                .filter(_.constValue.isEmpty)
                .zipWithIndex
            ) {
              val varName = s"var$i"
              i += 1

              val deserializeMethod = deserializeMethods(idx)
              val returnType = deserializeMethod.returnType()
              val innerType = returnType match {
                case pt: ParameterizedTypeName => pt.typeArguments().get(0)
                case _ => TypeName.get(property.typeMirror)
              }

              val deserializeMethodArguments: SList[Expr[?]] =
                if (
                  daoName != null && configStructureAnalysis
                    .hasDefaultOrIsInitializable(property)
                ) {
                  SList(context, daoVarOpt.get)
                } else {
                  SList(context)
                }

              val varRes = declare(
                TypeRef.of(returnType),
                s"${varName}Res",
                Expr.This
                  .call(deserializeMethod.name, deserializeMethodArguments*)
              )

              ifThen(varRes.call("isFailure")) {
                return_(varRes.cast(Types.Result(TypeRef.of(publicClassName))))
              }

              val propVar = declare(
                TypeRef.of(innerType),
                varName,
                varRes.call("getOrThrow")
              )
              constructorVars += propVar
            }

            val constructorCall = Expr.new_(
              TypeRef.of(implClassName),
              constructorVars.toList*
            )

            if (configStructureAnalysis.needsValidation(ast)) {
              return_(
                Expr
                  .staticCall(Types.Result, "ok", constructorCall)
                  .call(
                    "flatMap",
                    Expr.methodRef(Expr.This.field("validator"), "validate")
                  )
                  .cast(Types.Result(TypeRef.of(publicClassName)))
              )
            } else {
              return_(
                Expr.staticCall(
                  Types.Result,
                  "ok",
                  constructorCall.cast(TypeRef.of(publicClassName))
                )
              )
            }
        }
      } { e =>
        return_(Expr.staticCall(Types.Result, "fail", e))
      }
    }

    applyMethod.addCode(CodeBlockRenderer.render(dslBlock))
    builder.addMethod(applyMethod.build())
