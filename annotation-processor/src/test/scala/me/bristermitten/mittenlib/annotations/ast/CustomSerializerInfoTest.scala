package me.bristermitten.mittenlib.annotations.ast

import org.mockito.Mockito.mock
import javax.lang.model.element.TypeElement

import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class CustomSerializerInfoTest extends AnyFunSuite with Matchers:

  test("record methods") {
    val element1 = mock(classOf[TypeElement])
    val element2 = mock(classOf[TypeElement])

    val info1 = CustomSerializerInfo(element1, true)
    val info2 = CustomSerializerInfo(element1, true)
    val info3 = CustomSerializerInfo(element2, false)

    info1.serializerClass shouldBe element1
    info1.isStatic shouldBe true

    info1 shouldBe info2
    info1 should not be info3

    info1.hashCode() shouldBe info2.hashCode()
    info1.hashCode() should not be info3.hashCode()

    assert(info1.toString != null)
  }
