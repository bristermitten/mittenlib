package me.bristermitten.mittenlib.annotations.compile

import com.google.inject.Singleton
import me.bristermitten.mittenlib.annotations.domain.Property
import me.bristermitten.mittenlib.util.Strings

@Singleton
class MethodNames:
  private val SERIALIZE_METHOD_PREFIX = "serialize"
  private val DESERIALIZE_METHOD_PREFIX = "deserialize"

  def getDeserializeMethodName(property: Property): String =
    val name = Strings.capitalize(property.name)
    DESERIALIZE_METHOD_PREFIX + name

  def getSerializeMethodName(property: Property): String =
    val name = Strings.capitalize(property.name)
    SERIALIZE_METHOD_PREFIX + name
