@file:OptIn(kotlin.ExperimentalMultiplatform::class)
package com.postlain.foundation

/**
 * Optional JVM ABI marker: common logic remains Native-compatible while JVM
 * emits original static forwarders for Java/Android compatibility.
 * Other targets erase the annotation.
 */
@kotlin.OptionalExpectation
@Target(AnnotationTarget.FUNCTION, AnnotationTarget.PROPERTY, AnnotationTarget.PROPERTY_GETTER, AnnotationTarget.PROPERTY_SETTER)
expect annotation class JvmStatic()
