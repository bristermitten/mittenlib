package me.bristermitten.mittenlib.annotations.parser

import com.palantir.javapoet.TypeName
import io.toolisticon.aptk.tools.MessagerUtils
import javax.lang.model.`type`.TypeMirror
import javax.lang.model.element.Element
import scala.collection.mutable

abstract class CustomInfoRegistry[T]:
  private val infos = mutable.Map.empty[TypeName, mutable.LinkedHashSet[T]]

  def register(clazz: TypeName, info: T): Unit =
    infos.getOrElseUpdate(clazz, mutable.LinkedHashSet.empty[T]) += info

  def getCustomInfo(propertyType: TypeMirror): Option[T] =
    infos.get(TypeName.get(propertyType)).flatMap { registered =>
      if (registered.size > 1) {
        MessagerUtils.error(
          null: Element,
          s"Multiple custom registrations found for type $propertyType"
        )
      }
      registered.headOption
    }
