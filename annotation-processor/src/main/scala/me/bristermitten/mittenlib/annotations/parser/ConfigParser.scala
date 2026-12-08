package me.bristermitten.mittenlib.annotations.parser

import cats.data.ValidatedNel
import cats.implicits.*
import com.google.inject.Inject
import com.palantir.javapoet.{ClassName, TypeName}
import com.sun.source.tree.*
import com.sun.source.util.Trees
import io.toolisticon.aptk.tools.TypeMirrorWrapper
import io.toolisticon.aptk.tools.corematcher.AptkCoreMatchers
import io.toolisticon.aptk.tools.wrapper.TypeElementWrapper
import me.bristermitten.mittenlib.annotations.domain.{
  ConfigSettings,
  ConfigStructure,
  Constraint,
  Property,
  PropertyType,
  UnionTag,
  UnionVariant,
  DataKind
}
import me.bristermitten.mittenlib.annotations.compile.ConfigNameCache
import me.bristermitten.mittenlib.annotations.compile.ConfigurationClassNameGenerator
import me.bristermitten.mittenlib.annotations.compile.FieldNameGenerator
import me.bristermitten.mittenlib.annotations.compile.GeneratedTypeCache
import me.bristermitten.mittenlib.annotations.util.ElementsFinder
import me.bristermitten.mittenlib.annotations.util.TypesUtil
import me.bristermitten.mittenlib.annotations.util.NewtypeUtil
import me.bristermitten.mittenlib.config.*
import me.bristermitten.mittenlib.config.names.ConfigName
import me.bristermitten.mittenlib.config.names.NamingPattern
import me.bristermitten.mittenlib.config.validation.Validator
import org.jspecify.annotations.Nullable

import java.lang.annotation.Annotation
import java.util.Optional
import javax.annotation.processing.ProcessingEnvironment
import javax.lang.model.AnnotatedConstruct
import javax.lang.model.element.*
import javax.lang.model.`type`.{
  DeclaredType,
  PrimitiveType,
  TypeKind,
  TypeMirror
}
import io.toolisticon.aptk.tools.TypeMirrorWrapper
import io.toolisticon.aptk.tools.MessagerUtils

import scala.jdk.CollectionConverters.*
import scala.jdk.OptionConverters.*
import me.bristermitten.mittenlib.annotations.compile.SerializationCodeGenerator
import me.bristermitten.mittenlib.annotations.util.ConfigStructureAnalysis
import cats.data.NonEmptyList
import cats.data.Validated
import javax.lang.model.util.ElementFilter
import io.toolisticon.aptk.common.ToolingProvider
import java.lang.{Byte => JByte}
import java.lang.{Double => JDouble}
import java.lang.{Float => JFloat}
import java.lang.{Long => JLong}
import java.lang.{Short => JShort}
import java.math.BigDecimal
import java.math.BigInteger

case class ParserError(element: Element, message: String)

class ConfigParser @Inject() (
    private val typesUtil: TypesUtil,
    private val elementsFinder: ElementsFinder,
    private val configNameCache: ConfigNameCache,
    private val generatedTypeCache: GeneratedTypeCache,
    private val classNameGenerator: ConfigurationClassNameGenerator,
    private val serializationCodeGenerator: SerializationCodeGenerator,
    private val configStructureAnalysis: ConfigStructureAnalysis,
    private val constraintChecker: ConstraintChecker,
    processingEnv: ProcessingEnvironment,
    private val fieldNameGenerator: FieldNameGenerator
):
  ToolingProvider.setTooling(processingEnv)

  private val trees: Option[Trees] = try {
    Option(Trees.instance(processingEnv))
  } catch {
    case _: IllegalArgumentException => None
  }
  private val elements = processingEnv.getElementUtils
  private val types = processingEnv.getTypeUtils

  def getParsedStructure(element: TypeElement): ConfigStructure = {
    parse(element) match {
      case Right(structure) => structure
      case Left(errors)     =>
        throw new IllegalArgumentException(
          s"Invalid config: ${errors.map(_.message).mkString(", ")}"
        )
    }
  }

  def parse(
      element: TypeElement
  ): Either[List[ParserError], ConfigStructure] = {
    parseAbstract(element).toEither.leftMap(_.toList)
  }

  def parseAbstract(
      element: TypeElement
  ): ValidatedNel[ParserError, ConfigStructure] = {
    parseAbstract(element, None)
  }

  private def parseAbstract(
      element: TypeElement,
      parentPath: Option[List[ClassName]]
  ): ValidatedNel[ParserError, ConfigStructure] = {
    if (element.getKind == ElementKind.ENUM) {
      return ParserError(
        element,
        s"Enums cannot be annotated with @Config"
      ).invalidNel
    }
    val wrapper = TypeElementWrapper.wrap(element)
    val name = ClassName.get(element)

    // Enclosed configs
    val enclosedConfigsV = wrapper
      .filterEnclosedElements()
      .applyFilter(AptkCoreMatchers.IS_TYPE_ELEMENT)
      .applyFilter(AptkCoreMatchers.BY_ELEMENT_KIND)
      .filterByOneOf(ElementKind.CLASS, ElementKind.INTERFACE)
      .getResult
      .asScala
      .filter(e => typesUtil.getAnnotation(e, classOf[Config]) != null)
      .map(e =>
        parseAbstract(
          e,
          Some(parentPath.getOrElse(Nil) :+ name)
        )
      )
      .toList
      .sequence

    // Naming pattern
    val namingPattern = Option(
      typesUtil.getAnnotation(element, classOf[NamingPattern])
    )

    // Properties
    val propertiesV = getPropertiesIn(element, namingPattern)

    // Settings
    val settings = getSettings(element)

    // Parents/Superclasses
    val parentMirrors =
      (element.getSuperclass :: element.getInterfaces.asScala.toList)
        .filter(_.getKind != TypeKind.NONE)

    val parents = parentMirrors
      .map(TypeMirrorWrapper.wrap)
      .flatMap(_.getTypeElement.toScala)
      .map(_.unwrap())
      .map(ClassName.get)
      .filter(_ != ClassName.OBJECT)

    val structureV = if (wrapper.hasAnnotation(classOf[ConfigUnion])) {
      (enclosedConfigsV, propertiesV)
        .mapN { (enclosed, properties) =>
          // a root with properties needs every alternative to inherit them
          val invalidAlternatives =
            if (properties.isEmpty) Nil
            else
              enclosed
                .filter(alt => !configStructureParents(alt).contains(name))
          val errors = invalidAlternatives.map { alt =>
            val altElement =
              elements.getTypeElement(alt.name.canonicalName())
            ParserError(
              altElement,
              s"Alternative in union ${name.canonicalName()} MUST extend the union type when the union type has properties defined!"
            )
          }
          errors.toNel match {
            case Some(nel) => Validated.invalid(nel)
            case None      =>
              val variants = unionVariants(element, enclosed)
              warnAboutIgnored(element)
              unionTag(element, properties, variants).map { tag =>
                if (tag.isEmpty) {
                  warnAboutShadowed(variants)
                  warnAboutIndistinguishable(variants)
                }
                ConfigStructure.Union(
                  name,
                  parents,
                  settings,
                  enclosed,
                  properties,
                  variants,
                  tag
                )
              }
          }
        }
        .andThen(identity)
    } else if (parents.isEmpty) {
      (enclosedConfigsV, propertiesV).mapN { (enclosed, properties) =>
        ConfigStructure.Atomic(
          name,
          wrapper.isInterface,
          None,
          settings,
          properties,
          enclosed
        )
      }
    } else {
      if (wrapper.isClass) {
        if (parents.size > 1) {
          ParserError(
            element,
            s"Class ${element.getSimpleName} cannot extend more than one parent"
          ).invalidNel
        } else {
          (enclosedConfigsV, propertiesV).mapN { (enclosed, properties) =>
            ConfigStructure.Atomic(
              name,
              wrapper.isInterface,
              Some(parents.head),
              settings,
              properties,
              enclosed
            )
          }
        }
      } else {
        (enclosedConfigsV, propertiesV).mapN { (enclosed, properties) =>
          ConfigStructure.Intersection(
            name,
            parents,
            settings,
            properties,
            enclosed
          )
        }
      }
    }

    structureV.andThen { structure =>
      val properties = structure.properties
      val c1 = verifyZeroArgConstructor(element, properties)
      val c2 = verifySerializationRequirement(element, structure)
      val c3 = verifyDynamicInitializationRequirement(element, structure)
      val c4 = verifyTransientMethods(element)
      val c5 = verifyConstValPlacement(element)

      (c1, c2, c3, c4, c5).mapN { (_, _, _, _, _) =>
        putInCache(structure, element)
        structure
      }
    }
  }

  private def unionVariants(
      union: TypeElement,
      enclosed: List[ConfigStructure]
  ): List[UnionVariant] = {
    val newtypes = NewtypeUtil.getUnionAlternatives(union)
    val configs = enclosed.map(c => c.name -> c).toMap
    ElementFilter
      .typesIn(union.getEnclosedElements)
      .asScala
      .toList
      .flatMap { nested =>
        configs.get(ClassName.get(nested)).map(UnionVariant.Config(_)) ++
          Option.when(newtypes.contains(nested))(UnionVariant.Newtype(nested))
      }
  }

  private def warnAboutShadowed(variants: List[UnionVariant]): Unit = {
    val configs = variants.collect {
      case UnionVariant.Config(c: ConfigStructure.Atomic)       => c
      case UnionVariant.Config(c: ConfigStructure.Intersection) => c
    }
    for ((later, idx) <- configs.zipWithIndex)
      configs.take(idx).find(shadows(_, later)).foreach { earlier =>
        MessagerUtils.warning(
          elements.getTypeElement(later.name.canonicalName()),
          ConfigVerificationErrors.UNION_ALTERNATIVE_SHADOWED,
          later.name.simpleName(),
          earlier.name.simpleName()
        )
      }
  }

  /** Whether anything that loads as {@code later} also loads as {@code earlier}
    */
  private def shadows(
      earlier: ConfigStructure,
      later: ConfigStructure
  ): Boolean = {
    def keys(properties: List[Property]) =
      properties
        .map(p =>
          fieldNameGenerator.getConfigFieldName(p) -> p.typeMirror.toString
        )
        .toMap
    def required(c: ConfigStructure) =
      keys(c.properties.filter { p =>
        !p.hasDefault && !p.isNullable && !p.propertyType
          .isInstanceOf[PropertyType.OptionalProperty]
      })

    val laterRequired = required(later)
    val laterKeys = keys(later.properties)
    // constraints may reject what the later alternative accepts
    !configStructureAnalysis.hasConstraints(earlier) &&
    required(earlier).forall((k, t) => laterRequired.get(k).contains(t)) &&
    keys(earlier.properties).forall((k, t) => laterKeys.get(k).forall(_ == t))
  }

  /** The tag shared by the alternatives, or None if the union is untagged */
  private def unionTag(
      union: TypeElement,
      properties: List[Property],
      variants: List[UnionVariant]
  ): ValidatedNel[ParserError, Option[UnionTag]] = {
    val configs = variants.collect { case UnionVariant.Config(c) => c }
    def constants(c: ConfigStructure) =
      c.properties.filter(_.constValue.isDefined)

    if (configs.forall(constants(_).isEmpty)) return Validated.valid(None)

    val unionName = union.getSimpleName.toString
    def elementOf(c: ConfigStructure) =
      elements.getTypeElement(c.name.canonicalName())

    val newtypeErrors = variants.collect { case UnionVariant.Newtype(n) =>
      ParserError(
        n,
        s"Tagged union $unionName cannot have @Newtype alternatives"
      )
    }
    val shapeErrors = configs.flatMap {
      case c: ConfigStructure.Union =>
        Some(
          ParserError(
            elementOf(c),
            s"An alternative of tagged union $unionName cannot itself be a union"
          )
        )
      case c if constants(c).isEmpty =>
        Some(
          ParserError(
            elementOf(c),
            s"Every alternative of tagged union $unionName must declare @ConstVal"
          )
        )
      case _ => None
    }

    (newtypeErrors ++ shapeErrors).toNel match {
      case Some(errors) => Validated.invalid(errors)
      case None         =>
        val tagged = configs.flatMap(c => constants(c).map(c -> _))
        val names = tagged.map(_._2.name).distinct
        val duplicates = tagged
          .groupBy(_._2.constValue.get)
          .filter(_._2.size > 1)
          .keys
          .toList
        if (names.size > 1) {
          ParserError(
            union,
            s"Union $unionName can only have one @ConstVal tag, but found ${names.mkString(", ")}"
          ).invalidNel
        } else if (duplicates.nonEmpty) {
          ParserError(
            union,
            s"Alternatives of union $unionName share the @ConstVal value \"${duplicates.head}\""
          ).invalidNel
        } else {
          properties.find(_.name == names.head) match {
            case Some(root) if root.hasDefault =>
              ParserError(
                root.element,
                "A union tag cannot be a default method"
              ).invalidNel
            case Some(root) =>
              Validated.valid(
                Some(
                  UnionTag(
                    root,
                    tagged.map((c, p) => c -> p.constValue.get)
                  )
                )
              )
            case None =>
              ParserError(
                union,
                s"@ConstVal ${names.head}() must override a String method of a @ConfigUnion, but $unionName does not declare it"
              ).invalidNel
          }
        }
    }
  }

  /** The union method that a {@code @ConstVal} method overrides */
  private def overriddenUnionMethod(
      method: ExecutableElement
  ): Option[(TypeElement, ExecutableElement)] =
    method.getEnclosingElement
      .asInstanceOf[TypeElement]
      .getInterfaces
      .asScala
      .toList
      .flatMap(TypeMirrorWrapper.wrap(_).getTypeElement.toScala)
      .map(_.unwrap())
      .filter(typesUtil.getAnnotation(_, classOf[ConfigUnion]) != null)
      .flatMap(union =>
        elementsFinder
          .getPropertyMethods(union)
          .find(_.getSimpleName == method.getSimpleName)
          .map(union -> _)
      )
      .find(_._2.getReturnType.toString == "java.lang.String")

  /** Rejects {@code @ConstVal} wherever it would otherwise be ignored */
  private def verifyConstValPlacement(
      element: TypeElement
  ): ValidatedNel[ParserError, Unit] = {
    def tagged(type_ : TypeElement) =
      ElementFilter
        .methodsIn(type_.getEnclosedElements)
        .asScala
        .toList
        .filter(_.getAnnotation(classOf[ConstVal]) != null)

    val unread = tagged(element)
      .filter(m =>
        element.getKind != ElementKind.INTERFACE || !m.getParameters.isEmpty
      )
      .map(
        ParserError(
          _,
          "@ConstVal must override a String method of a @ConfigUnion"
        )
      )
    val unprocessed = ElementFilter
      .typesIn(element.getEnclosedElements)
      .asScala
      .toList
      .filter(typesUtil.getAnnotation(_, classOf[Config]) == null)
      .flatMap(nested =>
        tagged(nested).map(
          ParserError(
            _,
            s"${nested.getSimpleName} needs @Config, or its @ConstVal is ignored"
          )
        )
      )

    (unread ++ unprocessed).toNel match {
      case Some(errors) => Validated.invalid(errors)
      case None         => ().validNel
    }
  }

  private def warnAboutIgnored(union: TypeElement): Unit =
    ElementFilter
      .typesIn(union.getEnclosedElements)
      .asScala
      .filter(nested =>
        typesUtil.getAnnotation(nested, classOf[Config]) == null &&
          !NewtypeUtil.isNewtype(nested) &&
          nested.getInterfaces.asScala
            .flatMap(TypeMirrorWrapper.wrap(_).getTypeElement.toScala)
            .exists(_.unwrap() == union)
      )
      .foreach { nested =>
        MessagerUtils.warning(
          nested,
          ConfigVerificationErrors.UNION_ALTERNATIVE_IGNORED,
          nested.getSimpleName.toString
        )
      }

  /** Newtypes that save in a form an earlier alternative also accepts */
  private def warnAboutIndistinguishable(
      variants: List[UnionVariant]
  ): Unit = {
    def newtypeKind(variant: UnionVariant) = variant match {
      case UnionVariant.Newtype(n) => typesUtil.dataKind(n.asType())
      case _                       => None
    }
    def kind(variant: UnionVariant) = variant match {
      case UnionVariant.Config(_: ConfigStructure.Union) => None
      case UnionVariant.Config(_) => Some(DataKind.Mapping)
      case newtype                => newtypeKind(newtype)
    }
    def element(variant: UnionVariant) = variant match {
      case UnionVariant.Newtype(n) => n
      case UnionVariant.Config(c)  =>
        elements.getTypeElement(c.name.canonicalName())
    }

    def flatten(variant: UnionVariant): List[UnionVariant] = variant match {
      case UnionVariant.Config(union: ConfigStructure.Union) =>
        union.variants.flatMap(flatten)
      case other => List(other)
    }
    // pairs from the same nested union were reported when it was parsed
    val flat =
      variants.zipWithIndex.flatMap((v, origin) => flatten(v).map(_ -> origin))

    for (((later, origin), idx) <- flat.zipWithIndex)
      flat
        .take(idx)
        // two config alternatives are compared by their keys instead
        .collectFirst {
          case (earlier, from)
              if from != origin && kind(earlier).isDefined &&
                kind(earlier) == kind(later) &&
                (newtypeKind(earlier).isDefined || newtypeKind(
                  later
                ).isDefined) =>
            earlier
        }
        .foreach { earlier =>
          MessagerUtils.warning(
            element(later),
            ConfigVerificationErrors.UNION_ALTERNATIVE_INDISTINGUISHABLE,
            element(later).getSimpleName.toString,
            element(earlier).getSimpleName.toString
          )
        }
  }

  private def verifyTransientMethods(
      element: TypeElement
  ): ValidatedNel[ParserError, Unit] = {
    val abstractTransientMethods = elementsFinder
      .getAllMethods(element)
      .filter(m => typesUtil.getAnnotation(m, classOf[ConfigTransient]) != null)
      .filter(m => !m.isDefault && !m.getModifiers.contains(Modifier.STATIC))

    if (abstractTransientMethods.nonEmpty) {
      val errors = abstractTransientMethods.map { m =>
        ParserError(
          m,
          s"Method '${m.getSimpleName}' in @Config interface '${element.getSimpleName}' is annotated with @ConfigTransient but is not a default method. @ConfigTransient methods on interface configs must be default methods."
        )
      }
      Validated.invalid(
        NonEmptyList.fromListUnsafe(errors)
      )
    } else {
      ().validNel
    }
  }

  private def verifyZeroArgConstructor(
      element: TypeElement,
      properties: List[Property]
  ): ValidatedNel[ParserError, Unit] = {
    val hasAnyDefault = properties.exists(_.hasDefault)
    if (hasAnyDefault && element.getKind == ElementKind.CLASS) {
      val noArgConstructor = element.getEnclosedElements.asScala
        .filter(_.getKind == ElementKind.CONSTRUCTOR)
        .map(_.asInstanceOf[ExecutableElement])
        .find(_.getParameters.isEmpty)

      noArgConstructor match {
        case None =>
          ParserError(
            element,
            s"Class ${element.getSimpleName} has fields with default values, but is missing an accessible (non-private) zero-arguments constructor"
          ).invalidNel
        case Some(c) if c.getModifiers.contains(Modifier.PRIVATE) =>
          ParserError(
            element,
            s"Class ${element.getSimpleName} has fields with default values, but is missing an accessible (non-private) zero-arguments constructor"
          ).invalidNel
        case _ => ().validNel
      }
    } else {
      ().validNel
    }
  }

  private def verifySerializationRequirement(
      element: TypeElement,
      structure: ConfigStructure
  ): ValidatedNel[ParserError, Unit] = {
    if (!serializationCodeGenerator.isSerializationSupported(structure)) {
      val unsupported =
        serializationCodeGenerator.getUnsupportedSerializationProperties(
          structure
        )
      val unsupportedStr = unsupported.mkString(", ")
      if (structure.settings.requireSerialization) {
        ParserError(
          element,
          s"Serialization is required for this config, but it contains properties that cannot be serialized: $unsupportedStr"
        ).invalidNel
      } else {
        MessagerUtils.warning(
          element,
          ConfigVerificationErrors.SERIALIZATION_NOT_SUPPORTED_WARNING,
          unsupportedStr
        )
        ().validNel
      }
    } else {
      ().validNel
    }
  }

  private def verifyDynamicInitializationRequirement(
      element: TypeElement,
      structure: ConfigStructure
  ): ValidatedNel[ParserError, Unit] = {
    if (
      structure.settings.source.isDefined && !configStructureAnalysis
        .isDynamicallyInitializable(structure)
    ) {
      val missingDefaults = structure.properties
        .filter(p =>
          p.constValue.isEmpty && !p.hasDefault && !p.isNullable && !configStructureAnalysis
            .isTypeInitializable(p.propertyType)
        )
        .map(_.name)

      if (missingDefaults.nonEmpty) {
        val missingDefaultsStr = missingDefaults.mkString(", ")
        val sourceVal = structure.settings.source.get
        if (structure.settings.requireDynamicInitialization) {
          ParserError(
            element,
            s"Config ${structure.name.simpleName()} has a @Source but is not dynamically initializable because the following required properties lack default values: $missingDefaultsStr. " +
              s"You must provide a default configuration file (e.g. $sourceVal) in your jar's resources, " +
              s"or provide default values for these properties to avoid runtime errors. If you understand the risks but do not want to change the type, set requireDynamicInitialization to false to set this to a warning rather than error."
          ).invalidNel
        } else {
          MessagerUtils.warning(
            element,
            ConfigVerificationErrors.NOT_DYNAMICALLY_INITIALIZABLE,
            structure.name.simpleName(),
            missingDefaultsStr,
            sourceVal
          )
          ().validNel
        }
      } else {
        ().validNel
      }
    } else {
      ().validNel
    }
  }

  private def getPropertiesIn(
      element: TypeElement,
      namingPattern: Option[NamingPattern]
  ): ValidatedNel[ParserError, List[Property]] = {
    val wrapper = TypeElementWrapper.wrap(element)
    val elementsList = if (wrapper.isClass) {
      elementsFinder.getApplicableVariableElements(element)
    } else if (wrapper.isInterface) {
      elementsFinder.getPropertyMethods(element)
    } else {
      Nil
    }

    elementsList.map { propertyElement =>
      val propertyName = propertyElement.getSimpleName.toString
      val propertyTypeMirror = TypesUtil.getType(propertyElement)

      val configName = Option(
        typesUtil.getAnnotation(propertyElement, classOf[ConfigName])
      ).map(_.value())
      val namingPatternSub = Option(
        typesUtil.getAnnotation(propertyElement, classOf[NamingPattern])
      ).orElse(namingPattern)
      val isNullable = typesUtil.isNullable(propertyElement)

      val enumParsingScheme = Option(
        typesUtil.getAnnotation(propertyElement, classOf[EnumParsingScheme])
      )
      if (
        enumParsingScheme.isDefined &&
        propertyElement.getAnnotation(classOf[EnumParsingScheme]) != null &&
        !TypeMirrorWrapper.wrap(propertyTypeMirror).isEnum
      ) {
        MessagerUtils.warning(
          propertyElement,
          ConfigVerificationErrors.ENUM_PARSING_SCHEME_NOT_ENUM
        )
      }

      val hasDefault = propertyElement match {
        case m: ExecutableElement => m.isDefault
        case f: VariableElement   =>
          trees
            .flatMap { t =>
              Option(t.getPath(f)).map { path =>
                val tree = path.getLeaf.asInstanceOf[VariableTree]
                tree.getInitializer != null
              }
            }
            .getOrElse(true)
      }

      val constraints = parseConstraints(propertyElement)

      val defaultValueValidation = if (hasDefault) {
        val dvOpt = propertyElement match {
          case f: VariableElement   => getLiteralInitializerValue(f)
          case m: ExecutableElement => getLiteralReturnValue(m)
        }
        dvOpt match {
          case Some(dv) =>
            parseType(propertyTypeMirror, propertyElement, constraints)
              .andThen { pType =>
                validateDefaultValue(propertyElement, propertyName, pType, dv)
                  .map(_ => pType)
              }
          case None =>
            parseType(propertyTypeMirror, propertyElement, constraints)
        }
      } else {
        parseType(propertyTypeMirror, propertyElement, constraints)
      }

      val property = defaultValueValidation.map { pType =>
        Property(
          propertyName,
          pType,
          isNullable,
          hasDefault,
          namingPatternSub,
          configName,
          ClassName.get(element),
          propertyElement
        )
      }

      Option(propertyElement.getAnnotation(classOf[ConstVal])) match {
        case None           => property
        case Some(constVal) =>
          val method = propertyElement.asInstanceOf[ExecutableElement]
          overriddenUnionMethod(method) match {
            case None =>
              ParserError(
                method,
                "@ConstVal must override a String method of a @ConfigUnion"
              ).invalidNel
            case Some(_) if method.getAnnotation(classOf[ConfigName]) != null =>
              ParserError(
                method,
                "@ConfigName cannot be used with @ConstVal; the key comes from the union root"
              ).invalidNel
            case Some(_) if method.isDefault =>
              ParserError(
                method,
                "A union tag cannot be a default method"
              ).invalidNel
            case Some((union, root)) =>
              // the union reads the tag, so its naming rules decide the key
              property.map(
                _.copy(
                  hasDefault = false,
                  constValue = Some(constVal.value()),
                  configName = Option(
                    typesUtil.getAnnotation(root, classOf[ConfigName])
                  ).map(_.value()),
                  namingPattern = Option(
                    typesUtil.getAnnotation(root, classOf[NamingPattern])
                  ).orElse(
                    Option(
                      typesUtil.getAnnotation(union, classOf[NamingPattern])
                    )
                  )
                )
              )
          }
      }
    }.sequence
  }

  private def getSettings(element: TypeElement): ConfigSettings = {
    val namingPattern = Option(
      typesUtil.getAnnotation(element, classOf[NamingPattern])
    )
    val source =
      Option(typesUtil.getAnnotation(element, classOf[Source])).map(_.value())
    val config = Option(typesUtil.getAnnotation(element, classOf[Config]))
      .getOrElse {
        MessagerUtils.error(
          element,
          s"Class ${element.getSimpleName} does not have a @Config annotation"
        )
        throw new IllegalStateException(
          s"Config ${element.getSimpleName} is missing @Config annotation"
        )
      }

    val className = Option(config.className()).filter(_.nonEmpty)

    ConfigSettings(
      namingPattern,
      source,
      config.requireSerialization(),
      config.requireDynamicInitialization(),
      className
    )
  }

  private def parseType(
      tpe: TypeMirror,
      element: Element,
      constraints: List[Constraint]
  ): ValidatedNel[ParserError, PropertyType] = {
    verifyConstraintCompatibility(
      element,
      element.getSimpleName.toString,
      tpe,
      constraints
    ).andThen { _ =>
      val wrapped = TypeMirrorWrapper.wrap(tpe)
      val typeArguments =
        tpe match {
          case declaredType: DeclaredType =>
            declaredType.getTypeArguments.asScala.toList
          case _ => Nil
        }

      if (tpe.getKind.isPrimitive) {
        PropertyType.Primitive(TypeName.get(tpe), constraints).validNel
      } else if (wrapped.isEnum) {
        val scheme =
          Option(typesUtil.getAnnotation(element, classOf[EnumParsingScheme]))
            .map(_.value())
            .getOrElse(EnumParsingSchemes.EXACT_MATCH)
        PropertyType
          .EnumType(
            ClassName.get(
              tpe
                .asInstanceOf[DeclaredType]
                .asElement()
                .asInstanceOf[TypeElement]
            ),
            scheme,
            constraints
          )
          .validNel
      } else if (typesUtil.isConfigType(tpe)) {
        PropertyType
          .ConfigProperty(
            ClassName.get(
              tpe
                .asInstanceOf[DeclaredType]
                .asElement()
                .asInstanceOf[TypeElement]
            ),
            constraints
          )
          .validNel
      } else if (typesUtil.isCollection(tpe)) {
        if (typeArguments.isEmpty) {
          ParserError(
            element,
            s"Collection type ${tpe} is missing generic type arguments"
          ).invalidNel
        } else {
          val elemTpe = typeArguments.head
          val elemConstraints = parseConstraints(elemTpe)
          parseType(elemTpe, element, elemConstraints).map { elem =>
            if (typesUtil.isSet(tpe)) {
              PropertyType.Set(elem, constraints)
            } else {
              PropertyType.ListProperty(elem, constraints)
            }
          }
        }
      } else if (typesUtil.isMap(tpe)) {
        if (typeArguments.size < 2) {
          ParserError(
            element,
            s"Map type ${tpe} is missing generic type arguments"
          ).invalidNel
        } else {
          val keyTpe = typeArguments.head
          val valTpe = typeArguments(1)
          val keyConstraints = parseConstraints(keyTpe)
          val valConstraints = parseConstraints(valTpe)
          (
            parseType(keyTpe, element, keyConstraints),
            parseType(valTpe, element, valConstraints)
          ).mapN { (key, value) =>
            PropertyType.Map(key, value, constraints)
          }
        }
      } else {
        val canonicalName = wrapped.erasure().getQualifiedName
        if (canonicalName == classOf[Optional[?]].getName) {
          if (typeArguments.isEmpty) {
            ParserError(
              element,
              "Optional type is missing generic type argument"
            ).invalidNel
          } else {
            val elemTpe = typeArguments.head
            val elemConstraints = parseConstraints(elemTpe)
            parseType(elemTpe, element, elemConstraints).map { elem =>
              PropertyType.OptionalProperty(elem)
            }
          }
        } else {
          PropertyType
            .Object(
              ClassName.get(
                tpe
                  .asInstanceOf[DeclaredType]
                  .asElement()
                  .asInstanceOf[TypeElement]
              ),
              constraints
            )
            .validNel
        }
      }
    }
  }

  private def parseConstraints(
      construct: AnnotatedConstruct
  ): List[Constraint] = constraintChecker.parseConstraints(construct)

  private def getAnnotationValue[T](
      mirror: AnnotationMirror,
      key: String
  ): Option[T] = {
    mirror.getElementValues.asScala
      .find { case (element, _) =>
        element.getSimpleName.toString == key
      }
      .map { case (_, value) =>
        value.getValue.asInstanceOf[T]
      }
  }

  private def getAnnotationNumericValue(
      mirror: AnnotationMirror,
      key: String
  ): Option[Double] = {
    mirror.getElementValues.asScala
      .find { case (element, _) =>
        element.getSimpleName.toString == key
      }
      .flatMap { case (_, value) =>
        value.getValue match {
          case n: Number => Some(n.doubleValue())
          case _         => None
        }
      }
  }

  private def getASTLeaf(element: Element): Option[Tree] =
    trees.flatMap { t =>
      Option(t.getPath(element)).map(_.getLeaf)
    }

  private def getLiteralInitializerValue(
      element: VariableElement
  ): Option[Any] = {
    getASTLeaf(element).flatMap {
      case vt: VariableTree =>
        Option(vt.getInitializer).flatMap { init =>
          getExpressionValue(init)
        }
      case _ => None
    }
  }

  private def getLiteralReturnValue(element: ExecutableElement): Option[Any] = {
    getASTLeaf(element).flatMap {
      case mt: MethodTree =>
        Option(mt.getBody).flatMap { body =>
          body.getStatements.asScala.collectFirst { case rt: ReturnTree =>
            getExpressionValue(rt.getExpression)
          }.flatten
        }
      case _ => None
    }
  }

  private def getExpressionValue(tree: ExpressionTree): Option[Any] = {
    tree match {
      case lt: LiteralTree => Some(lt.getValue)
      case ut: UnaryTree if ut.getKind == Tree.Kind.UNARY_MINUS =>
        getExpressionValue(ut.getExpression).map {
          case n: Number => -n.doubleValue()
          case other     => other
        }
      case _ => None
    }
  }

  private def validateDefaultValue(
      element: Element,
      name: String,
      propertyType: PropertyType,
      defaultValue: Any
  ): ValidatedNel[ParserError, Unit] = {
    val violations = getConstraints(propertyType).flatMap { constraint =>
      validateValueAgainstConstraint(defaultValue, constraint).map(msg =>
        s"Default value $defaultValue for property '$name' is invalid: $msg"
      )
    }

    if (violations.isEmpty) ().validNel
    else violations.map(msg => ParserError(element, msg)).toNel.get.invalid
  }

  private def getConstraints(pt: PropertyType): List[Constraint] = pt match {
    case PropertyType.Primitive(_, cs)       => cs
    case PropertyType.Object(_, cs)          => cs
    case PropertyType.ListProperty(elem, cs) => cs ++ getConstraints(elem)
    case PropertyType.Map(key, value, cs)    =>
      cs ++ getConstraints(key) ++ getConstraints(value)
    case PropertyType.Set(elem, cs)          => cs ++ getConstraints(elem)
    case PropertyType.ConfigProperty(_, cs)  => cs
    case PropertyType.EnumType(_, _, cs)     => cs
    case PropertyType.OptionalProperty(elem) => getConstraints(elem)
  }

  private def validateValueAgainstConstraint(
      value: Any,
      constraint: Constraint
  ): Option[String] = {
    constraint match {
      case Constraint.Positive =>
        value match {
          case n: Number if n.doubleValue() <= 0 => Some("Must be positive")
          case _                                 => None
        }
      case Constraint.Negative =>
        value match {
          case n: Number if n.doubleValue() >= 0 => Some("Must be negative")
          case _                                 => None
        }
      case Constraint.Min(min) =>
        value match {
          case n: Number if n.doubleValue() < min =>
            Some(s"Must be at least $min")
          case _ => None
        }
      case Constraint.Max(max) =>
        value match {
          case n: Number if n.doubleValue() > max =>
            Some(s"Must be at most $max")
          case _ => None
        }
      case Constraint.Range(min, max) =>
        value match {
          case n: Number if n.doubleValue() < min || n.doubleValue() > max =>
            Some(s"Must be between $min and $max")
          case _ => None
        }
      case Constraint.NotBlank =>
        value match {
          case s: String if s.trim.isEmpty => Some("Must not be blank")
          case _                           => None
        }
      case _ => None
    }
  }

  private def verifyConstraintCompatibility(
      element: Element,
      name: String,
      tpe: TypeMirror,
      constraints: List[Constraint]
  ): ValidatedNel[ParserError, Unit] = {
    val isNumeric = isNumericType(tpe)
    val isString = isStringType(tpe)
    val typeNameStr = TypeName.get(tpe).toString

    val errors = constraints.flatMap {
      case Constraint.Positive =>
        if (!isNumeric)
          Some(
            ParserError(
              element,
              s"Constraint annotation @Positive cannot be applied to type $typeNameStr. Expected a numeric type."
            )
          )
        else None
      case Constraint.Negative =>
        if (!isNumeric)
          Some(
            ParserError(
              element,
              s"Constraint annotation @Negative cannot be applied to type $typeNameStr. Expected a numeric type."
            )
          )
        else None
      case Constraint.Min(_) =>
        if (!isNumeric)
          Some(
            ParserError(
              element,
              s"Constraint annotation @Min cannot be applied to type $typeNameStr. Expected a numeric type."
            )
          )
        else None
      case Constraint.Max(_) =>
        if (!isNumeric)
          Some(
            ParserError(
              element,
              s"Constraint annotation @Max cannot be applied to type $typeNameStr. Expected a numeric type."
            )
          )
        else None
      case Constraint.Range(_, _) =>
        if (!isNumeric)
          Some(
            ParserError(
              element,
              s"Constraint annotation @Range cannot be applied to type $typeNameStr. Expected a numeric type."
            )
          )
        else None
      case Constraint.NotBlank =>
        if (!isString)
          Some(
            ParserError(
              element,
              s"Constraint annotation @NotBlank cannot be applied to type $typeNameStr. Expected a String or CharSequence."
            )
          )
        else None
      case Constraint.Custom(validatorClass) =>
        verifyCustomValidator(element, validatorClass, tpe)
    }

    if (errors.isEmpty) ().validNel
    else errors.toNel.get.invalid
  }

  private def verifyCustomValidator(
      element: Element,
      validatorClass: ClassName,
      propertyType: TypeMirror
  ): Option[ParserError] = {
    val validatorElement =
      elements.getTypeElement(classOf[Validator[?]].getName)
    val customElement = elements.getTypeElement(validatorClass.canonicalName())
    if (customElement == null) {
      Some(
        ParserError(
          element,
          s"Custom validator class ${validatorClass.canonicalName()} not found"
        )
      )
    } else {
      val boxedType = if (propertyType.getKind.isPrimitive) {
        types.boxedClass(propertyType.asInstanceOf[PrimitiveType]).asType()
      } else {
        propertyType
      }
      val wildcard = types.getWildcardType(null, boxedType)
      val expectedValidatorType =
        types.getDeclaredType(validatorElement, wildcard)
      val propertyTypeNameStr = TypeName.get(propertyType).toString
      if (!types.isAssignable(customElement.asType(), expectedValidatorType)) {
        Some(
          ParserError(
            element,
            s"Constraint annotation @ValidateWith(${validatorClass.simpleName()}.class) cannot be applied to type $propertyTypeNameStr. Expected a Validator compatible with $propertyTypeNameStr."
          )
        )
      } else {
        None
      }
    }
  }

  private def isNumericType(typeMirror: TypeMirror): Boolean = {
    if (typeMirror.getKind.isPrimitive) {
      typeMirror.getKind match {
        case TypeKind.BYTE | TypeKind.SHORT | TypeKind.INT | TypeKind.LONG |
            TypeKind.FLOAT | TypeKind.DOUBLE =>
          true
        case _ => false
      }
    } else {
      val element = types.asElement(typeMirror)
      if (element != null && element.isInstanceOf[TypeElement]) {
        val typeStr =
          element.asInstanceOf[TypeElement].getQualifiedName.toString
        typeStr == classOf[JByte].getName ||
        typeStr == classOf[JShort].getName ||
        typeStr == classOf[Integer].getName ||
        typeStr == classOf[JLong].getName ||
        typeStr == classOf[JFloat].getName ||
        typeStr == classOf[JDouble].getName ||
        typeStr == classOf[BigInteger].getName ||
        typeStr == classOf[BigDecimal].getName
      } else {
        false
      }
    }
  }

  private def isStringType(typeMirror: TypeMirror): Boolean = {
    val element = types.asElement(typeMirror)
    if (element != null && element.isInstanceOf[TypeElement]) {
      val typeStr = element.asInstanceOf[TypeElement].getQualifiedName.toString
      typeStr == classOf[String].getName || typeStr == classOf[
        CharSequence
      ].getName
    } else {
      false
    }
  }

  private def configStructureParents(
      structure: ConfigStructure
  ): List[ClassName] =
    structure match {
      case a: ConfigStructure.Atomic       => a.parentClass.toList
      case i: ConfigStructure.Intersection => i.roots
      case u: ConfigStructure.Union        => u.parents
    }

  private def putInCache(ast: ConfigStructure, element: TypeElement): Unit = {
    // Put domain entry first so enclosed configs can find this parent in buildEnclosedIn
    configNameCache.putDomain(ast)
    // Cache enclosed configs (they need parent in domain cache for buildEnclosedIn)
    for (enclosed <- ast.enclosed) {
      val enclosedElement =
        elements.getTypeElement(enclosed.name.canonicalName())
      if (enclosedElement != null) {
        putInCache(enclosed, enclosedElement)
      }
    }
    // Generate concrete class name

    generatedTypeCache.put(
      element,
      classNameGenerator.getConcreteConfigClassName(ast).canonicalName()
    )
  }
