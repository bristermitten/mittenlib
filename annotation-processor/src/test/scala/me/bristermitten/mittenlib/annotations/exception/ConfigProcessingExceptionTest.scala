package me.bristermitten.mittenlib.annotations.exception

import org.scalatest.funsuite.AnyFunSuite
import org.scalatest.matchers.should.Matchers

class ConfigProcessingExceptionTest extends AnyFunSuite with Matchers:

  test("constructor") {
    val cause = new RuntimeException("root cause")
    val exception = new ConfigProcessingException("error occurred", cause)

    exception.getMessage shouldBe "error occurred"
    assert(exception.getCause eq cause)
  }
