package me.bristermitten.mittenlib.annotations.ast

import org.mockito.Mockito.mock
import javax.lang.model.element.TypeElement

import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class CustomDeserializerInfoTest extends AnyFunSuite with Matchers:

  test("record methods") {
    val element1 = mock(classOf[TypeElement])
    val element2 = mock(classOf[TypeElement])

    val info1 = CustomDeserializerInfo(element1, true, false)
    val info2 = CustomDeserializerInfo(element1, true, false)
    val info3 = CustomDeserializerInfo(element2, false, true)

    info1.deserializerClass shouldBe element1
    info1.isStatic shouldBe true
    info1.isFallback shouldBe false

    info1 shouldBe info2
    info1 should not be info3

    info1.hashCode() shouldBe info2.hashCode()
    info1.hashCode() should not be info3.hashCode()

    assert(info1.toString != null)
  }
