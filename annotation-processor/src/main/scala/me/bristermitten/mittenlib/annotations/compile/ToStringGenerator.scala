package me.bristermitten.mittenlib.annotations.compile

import com.google.inject.Inject
import com.palantir.javapoet.ClassName
import com.palantir.javapoet.MethodSpec
import javax.lang.model.element.Modifier
import me.bristermitten.mittenlib.annotations.domain.Property
import scala.jdk.CollectionConverters.*

import _root_.me.bristermitten.mittenlib.codegen.dsl.*
import _root_.me.bristermitten.mittenlib.codegen.dsl.BlockBuilder.*
import _root_.me.bristermitten.mittenlib.codegen.dsl.given
import com.palantir.javapoet.ArrayTypeName
import com.palantir.javapoet.TypeName

/** Generates toString methods for configuration classes. This class creates a
  * standard toString implementation that includes all properties of a
  * configuration class in a readable format.
  */
class ToStringGenerator @Inject() ():

  /** Generates a toString method for a configuration class.
    */
  def generateToString(
      properties: List[Property],
      className: ClassName
  ): MethodSpec =
    val fields = properties.map { p =>
      val t = TypeRef.of(TypeName.get(p.typeMirror))
      val isArr = TypeName
        .get(p.typeMirror)
        .isInstanceOf[ArrayTypeName]
      SharedField(
        name = p.name,
        tpe = t,
        accessor = receiver =>
          if (receiver == Expr.This) Var(p.name, t)
          else receiver.field(p.name),
        isArray = isArr
      )
    }

    val methodDecl = BoilerplateHelper.toStringDecl(className, fields, ",")
    CodeBlockRenderer.renderMethod(methodDecl)
