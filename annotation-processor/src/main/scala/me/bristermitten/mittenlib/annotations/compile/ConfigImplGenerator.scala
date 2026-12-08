package me.bristermitten.mittenlib.annotations.compile

import com.google.inject.Inject
import com.palantir.javapoet.*
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.{Optional => JOptional}
import javax.annotation.processing.Generated
import javax.lang.model.element.{ExecutableElement, Modifier, TypeElement}
import javax.lang.model.`type`.TypeMirror
import me.bristermitten.mittenlib.annotations.domain.*
import me.bristermitten.mittenlib.annotations.config.ConfigProcessor
import me.bristermitten.mittenlib.annotations.util.ConfigStructureAnalysis
import me.bristermitten.mittenlib.config.Configuration
import me.bristermitten.mittenlib.config.GeneratedConfig
import me.bristermitten.mittenlib.config.Source
import me.bristermitten.mittenlib.config.exception.ConfigLoadingErrors
import javax.annotation.processing.ProcessingEnvironment
import scala.jdk.CollectionConverters.*
import scala.jdk.OptionConverters.*
import java.lang.{Boolean => JBoolean}
import org.jspecify.annotations.NonNull
import org.jspecify.annotations.Nullable

class ConfigImplGenerator @Inject() (
    private val accessorGenerator: AccessorGenerator,
    private val toStringGenerator: ToStringGenerator,
    private val equalsHashCodeGenerator: EqualsHashCodeGenerator,
    private val configurationClassNameGenerator: ConfigurationClassNameGenerator,
    private val configNameCache: ConfigNameCache,
    private val configStructureAnalysis: ConfigStructureAnalysis,
    processingEnv: ProcessingEnvironment
):
  private val elements = processingEnv.getElementUtils

  /** Generates a JavaFile containing the implementation class for the given
    * configuration structure.
    *
    * @param ast
    *   The abstract configuration structure to generate an implementation for
    * @return
    *   A JavaFile containing the generated implementation class
    */
  def emit(ast: ConfigStructure): JavaFile =
    val dtoType = elements.getTypeElement(ast.name.canonicalName())
    val configImplClassName =
      configurationClassNameGenerator.translateConfigClassName(ast)
    val source = TypeSpec
      .classBuilder(configImplClassName)
      .addJavadoc(
        """Generated data implementation of {@link $T}.
          |""".stripMargin,
        dtoType
      )

    emitInto(ast, source)

    JavaFile
      .builder(configImplClassName.packageName(), source.build())
      .skipJavaLangImports(true)
      .build()

  /** Adds all necessary elements to the {@link TypeSpec.Builder} to create a
    * complete implementation class.
    */
  private def emitInto(
      ast: ConfigStructure,
      source: TypeSpec.Builder
  ): Unit =
    val configImplClassName =
      configurationClassNameGenerator.translateConfigClassName(ast)
    source.addModifiers(Modifier.PUBLIC)
    makeAbstractIfUnion(ast, source)
    addSourceElement(ast, source)
    source.addSuperinterface(ast.name)
    addInnerDefaultMethodImpl(source, ast)
    addGeneratedConfigAnnotations(ast, source)
    addNestedClassModifiers(ast, source)
    addProperties(ast, source)
    configNameCache
      .lookupDomain(ast.name)
      .foreach(rawAst => accessorGenerator.createWithMethods(source, rawAst))
    addAllArgsConstructor(source, ast)
    // with only constants, the all-args constructor already takes no arguments
    if (
      configStructureAnalysis.isDynamicallyInitializable(ast) &&
      ast.properties.exists(_.constValue.isEmpty)
    ) {
      addNoArgsConstructor(source, ast)
    }
    addStandardObjectMethods(ast, configImplClassName, source)
    addChildClasses(ast, source)

  private def makeAbstractIfUnion(
      ast: ConfigStructure,
      source: TypeSpec.Builder
  ): Unit =
    ast match {
      case _: ConfigStructure.Union =>
        source.addModifiers(Modifier.ABSTRACT)
      case _ =>
    }

  /** Adds the static {@code config(fileName)} factory, and the {@code CONFIG}
    * field if a {@link Source} is defined.
    */
  private def addSourceElement(
      ast: ConfigStructure,
      builder: TypeSpec.Builder
  ): Unit =
    val configurationType = ParameterizedTypeName
      .get(ClassName.get(classOf[Configuration[?]]), ast.name)

    builder.addMethod(
      MethodSpec
        .methodBuilder("config")
        .addJavadoc(
          "Describes a {@link $T} loaded from the given file.\n",
          ast.name
        )
        .addModifiers(Modifier.PUBLIC, Modifier.STATIC)
        .returns(configurationType)
        .addParameter(classOf[String], "fileName")
        .addStatement(
          "return new $T<>(fileName, $T.class, $T.class, $T.class, $T.class)",
          classOf[Configuration[?]],
          ast.name,
          configurationClassNameGenerator.translateConfigClassName(ast),
          configurationClassNameGenerator.getDeserializerClassName(ast),
          configurationClassNameGenerator.getSerializerClassName(ast)
        )
        .build()
    )

    ast.settings.source.foreach { sourceVal =>
      builder.addField(
        FieldSpec
          .builder(configurationType, "CONFIG")
          .addModifiers(Modifier.PUBLIC, Modifier.STATIC, Modifier.FINAL)
          .initializer("config($S)", sourceVal)
          .build()
      )
    }

  /** Adds {@link GeneratedConfig} and {@link Generated} annotations to the
    * class.
    */
  private def addGeneratedConfigAnnotations(
      ast: ConfigStructure,
      source: TypeSpec.Builder
  ): Unit =
    val uninitializableProperties = ast.properties
      .filter(p =>
        p.constValue.isEmpty
          && !p.hasDefault
          && !p.isNullable
          && !configStructureAnalysis.isTypeInitializable(p.propertyType)
      )
      .map(_.name)

    val generatedConfigBuilder = AnnotationSpec
      .builder(classOf[GeneratedConfig])
      .addMember("source", "$T.class", ast.name)
      .addMember(
        "isDynamicallyInitializable",
        "$L",
        JBoolean
          .valueOf(configStructureAnalysis.isDynamicallyInitializable(ast))
      )

    for (property <- uninitializableProperties) {
      generatedConfigBuilder.addMember(
        "uninitializableProperties",
        "$S",
        property
      )
    }

    source.addAnnotation(generatedConfigBuilder.build())
    source.addAnnotation(GeneratorUtil.generatedAnnotation(true))

  /** Ensures nested classes are marked as {@code static} .
    */
  private def addNestedClassModifiers(
      ast: ConfigStructure,
      source: TypeSpec.Builder
  ): Unit =
    if (ast.name.enclosingClassName() != null) {
      source.addModifiers(Modifier.STATIC)
    }

  /** Adds all properties as fields and accessors to the implementation class.
    */
  private def addProperties(
      ast: ConfigStructure,
      source: TypeSpec.Builder
  ): Unit =
    for (property <- ast.properties) {
      addProperty(property, source)
    }

  /** Adds {@code equals} and {@code hashCode} methods, and {@code toString}
    */
  private def addStandardObjectMethods(
      ast: ConfigStructure,
      configImplClassName: ClassName,
      source: TypeSpec.Builder
  ): Unit =
    val toString = toStringGenerator.generateToString(
      ast.properties,
      configImplClassName
    )
    source.addMethod(toString)

    source.addMethod(
      equalsHashCodeGenerator.generateEquals(
        configImplClassName,
        ast.properties
      )
    )
    source.addMethod(
      equalsHashCodeGenerator.generateHashCode(ast.properties)
    )

  /** Recursively adds implementation classes for enclosed configuration
    * structures.
    */
  private def addChildClasses(
      ast: ConfigStructure,
      source: TypeSpec.Builder
  ): Unit =
    for (child <- ast.enclosed) {
      val childClassName =
        configurationClassNameGenerator.translateConfigClassName(child)
      val childBuilder = TypeSpec.classBuilder(childClassName)
      emitInto(child, childBuilder)
      source.addType(childBuilder.build())
    }

  private def getAnnotatedPropertyType(property: Property): TypeName =
    val nullityAnnotation =
      if (property.isNullable) classOf[Nullable]
      else classOf[NonNull]
    configurationClassNameGenerator
      .publicPropertyClassName(property.typeMirror)
      .annotated(AnnotationSpec.builder(nullityAnnotation).build())

  /** Adds a single property as a private final field and its corresponding
    * getter.
    */
  private def addProperty(
      property: Property,
      source: TypeSpec.Builder
  ): Unit =
    val field = FieldSpec
      .builder(
        getAnnotatedPropertyType(property),
        property.name,
        Modifier.FINAL,
        Modifier.PRIVATE
      )
      .build()

    source.addField(field)
    accessorGenerator.createGetterMethodOverriding(
      source,
      property.element.asInstanceOf[ExecutableElement],
      field
    )

  /** Adds an all-argument constructor to the implementation class.
    */
  private def addAllArgsConstructor(
      source: TypeSpec.Builder,
      ast: ConfigStructure
  ): Unit =
    val constructor = MethodSpec
      .constructorBuilder()
      .addJavadoc(
        "Constructs a new implementation instance with all properties populated.\n"
      )
      .addModifiers(Modifier.PUBLIC)

    addPropertyParameters(ast, constructor)

    source.addMethod(constructor.build())

  /** Adds constructor parameters and initialization statements for all
    * properties.
    */
  private def addPropertyParameters(
      ast: ConfigStructure,
      constructor: MethodSpec.Builder
  ): Unit =
    for (property <- ast.properties) {
      property.constValue match {
        case Some(value) =>
          constructor.addStatement("this.$N = $S", property.name, value)
        case None =>
          constructor.addParameter(createPropertyParameter(property))
          constructor.addStatement("this.$N = $N", property.name, property.name)
      }
    }

  private def createPropertyParameter(property: Property): ParameterSpec =
    val builder = ParameterSpec
      .builder(
        getAnnotatedPropertyType(property),
        property.name
      )
      .addModifiers(Modifier.FINAL)

    builder.build()

  private def addNoArgsConstructor(
      source: TypeSpec.Builder,
      ast: ConfigStructure
  ): Unit =
    val constructor = MethodSpec
      .constructorBuilder()
      .addJavadoc(
        "Constructs a new implementation instance with default values.\n"
      )
      .addModifiers(Modifier.PUBLIC)

    for (property <- ast.properties; value <- property.constValue) {
      constructor.addStatement("this.$N = $S", property.name, value)
    }

    val innerName = configurationClassNameGenerator.getInnerDaoName(ast)
    if (innerName != null) {
      constructor.addStatement(
        "$T defaultAccess = new $T()",
        innerName,
        innerName
      )
      for (property <- ast.properties if property.constValue.isEmpty) {
        constructor.addStatement(
          "this.$N = defaultAccess.$N()",
          property.name,
          property.name
        )
      }
    } else {
      for (property <- ast.properties if property.constValue.isEmpty) {
        val typeName = configurationClassNameGenerator.publicPropertyClassName(
          property.typeMirror
        )
        if (typeName.isPrimitive) {
          if (typeName == TypeName.BOOLEAN) {
            constructor.addStatement("this.$N = false", property.name)
          } else {
            constructor.addStatement("this.$N = 0", property.name)
          }
        } else {
          constructor.addStatement("this.$N = null", property.name)
        }
      }
    }

    source.addMethod(constructor.build())

  /** Create a dummy class/interface named "DefaultMethodAccess".
    */
  private def addInnerDefaultMethodImpl(
      typeSpecBuilder: TypeSpec.Builder,
      ast: ConfigStructure
  ): Unit =
    Option(configurationClassNameGenerator.getInnerDaoName(ast))
      .foreach { innerName =>
        val concreteConfigClassName =
          configurationClassNameGenerator.translateConfigClassName(ast)
        val innerBuilder = TypeSpec.classBuilder(innerName)
        innerBuilder.addModifiers(Modifier.PUBLIC, Modifier.STATIC)
        innerBuilder.addSuperinterface(ast.name)

        for (
          property <- ast.properties
          if !property.hasDefault
        ) {
          val methodBuilder = MethodSpec
            .methodBuilder(property.name)
            .addModifiers(Modifier.PUBLIC)
            .addAnnotation(classOf[Override])
            .returns(
              configurationClassNameGenerator
                .publicPropertyClassName(property.typeMirror)
            )

          if (
            configStructureAnalysis.isTypeInitializable(property.propertyType)
          ) {
            property.propertyType match {
              case PropertyType.ConfigProperty(className, _) =>
                val concreteType =
                  configurationClassNameGenerator.translateConfigClassName(
                    className
                  )
                methodBuilder.addStatement("return new $T()", concreteType)
              case PropertyType.OptionalProperty(_) =>
                methodBuilder.addStatement(
                  "return $T.empty()",
                  classOf[JOptional[?]]
                )
              case other =>
                throw new IllegalStateException(
                  s"Type marked initializable but has no default generator: $other"
                )
            }
          } else if (property.isNullable) {
            methodBuilder.addStatement("return null")
          } else {
            methodBuilder.addStatement(
              "throw $T.defaultValueProxyException($T.class, $S)",
              classOf[ConfigLoadingErrors],
              concreteConfigClassName,
              property.name
            )
          }
          innerBuilder.addMethod(methodBuilder.build())
        }

        typeSpecBuilder.addType(innerBuilder.build())
      }
