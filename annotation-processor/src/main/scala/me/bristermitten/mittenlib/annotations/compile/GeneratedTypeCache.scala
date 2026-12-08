package me.bristermitten.mittenlib.annotations.compile

import com.google.common.annotations.Beta
import com.google.common.collect.{BiMap, HashBiMap}
import com.google.inject.Singleton

import javax.lang.model.element.TypeElement
import scala.jdk.CollectionConverters.*

@Beta
@Singleton
class GeneratedTypeCache:
  private val generatedSpecs: BiMap[TypeElement, String] = HashBiMap.create()

  def getByName(name: String): Set[TypeElement] =
    generatedSpecs.asScala.collect {
      case (element, spec) if spec.contains(name) || name.contains(spec) =>
        element
    }.toSet

  def put(source: TypeElement, name: String): Unit =
    generatedSpecs.put(source, name)
