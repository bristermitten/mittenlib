package me.bristermitten.mittenlib.annotations.util

import com.google.inject.Inject
import io.toolisticon.aptk.tools.TypeMirrorWrapper
import me.bristermitten.mittenlib.config.ConfigTransient

import javax.lang.model.element.ElementKind
import javax.lang.model.element.ExecutableElement
import javax.lang.model.element.Modifier
import javax.lang.model.element.TypeElement
import javax.lang.model.util.Elements
import scala.jdk.CollectionConverters.*
import javax.lang.model.element.Element

/** Helper class for working with {@link Elements} */
class ElementsFinder @Inject() (private val elements: Elements):

  private def isTransient(element: Element): Boolean =
    element.getAnnotation(classOf[ConfigTransient]) != null ||
      element.getAnnotationMirrors.asScala.exists(mirror =>
        mirror.getAnnotationType.asElement.getSimpleName.toString == "ConfigTransient"
      )

  /** Get all the methods in a given {@link TypeElement}, including inherited
    * ones. This will only return methods, not constructors or initializers.
    *
    * @param rootElement
    *   The type to search for methods
    * @return
    *   All the methods in the given type
    */
  def getAllMethods(
      rootElement: TypeElement
  ): List[ExecutableElement] =
    elements
      .getAllMembers(rootElement)
      .asScala
      .filter(_.getKind == ElementKind.METHOD)
      .map(_.asInstanceOf[ExecutableElement])
      .toList

  def getPropertyMethods(
      rootElement: TypeElement
  ): List[ExecutableElement] =
    getAllMethods(rootElement)
      .filter(_.getParameters.isEmpty)
      .filter(!isTransient(_)) // ignore transient
      .filter(method =>
        TypeMirrorWrapper
          .wrap(method.getEnclosingElement.asType())
          .getQualifiedName != "java.lang.Object"
      )
