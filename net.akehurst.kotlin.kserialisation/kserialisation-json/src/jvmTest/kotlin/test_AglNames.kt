/**
 * Copyright (C) 2026 Dr. David H. Akehurst (http://dr.david.h.akehurst.net)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.akehurst.kotlin.kserialisation.json.test

import net.akehurst.kotlin.kserialisation.json.KSerialiserJson
import net.akehurst.kotlinx.reflect.KotlinxReflect
import net.akehurst.language.base.api.QualifiedName
import net.akehurst.language.base.api.SimpleName
import net.akehurst.language.base.processor.AglBase
import net.akehurst.language.types.api.PropertyCharacteristic.*
import net.akehurst.language.types.asm.StdLibDefault
import net.akehurst.language.types.builder.typesDomain
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

data class TestNamedBBB(
    val name: SimpleName,
    val qname: QualifiedName
)

/**
 * Round trips of agl's name types (SimpleName, QualifiedName), using agl's own types model for them (AglBase).
 * They are value types (Kotlin value classes) since agl 4.2.4.10, data types before.
 */
class test_AglNames {

    private val sut = KSerialiserJson()

    @BeforeTest
    fun setup() {
        this.sut.registerKotlinStdPrimitives()
        val baseApi = AglBase.typesDomain.namespace.first { it.qualifiedName.value == "net.akehurst.language.base.api" }
        this.sut.configureFromTypeModel(AglBase.typesDomain)
        this.sut.configureFromTypeModel(typesDomain("test", true, listOf(StdLibDefault, baseApi)) {
            namespace("net.akehurst.kotlin.kserialisation.json.test", listOf("std", "net.akehurst.language.base.api")) {
                data("TestNamedBBB") {
                    constructor_ {
                        parameter(setOf(), "name", "SimpleName")
                        parameter(setOf(), "qname", "QualifiedName")
                    }
                    propertyOf(setOf(CMP, VAL), "name", "SimpleName")
                    propertyOf(setOf(CMP, VAL), "qname", "QualifiedName")
                }
            }
        })
        // kotlinx-reflect constructs the objects when reading, on every platform
        KotlinxReflect.registerClass("net.akehurst.language.base.api.SimpleName", SimpleName::class)
        KotlinxReflect.registerClass("net.akehurst.language.base.api.QualifiedName", QualifiedName::class)
        KotlinxReflect.registerClass("net.akehurst.kotlin.kserialisation.json.test.TestNamedBBB", TestNamedBBB::class)
        this.sut.registry.resolveImports()
    }

    private inline fun <reified T : Any> roundTrip(data: T): Pair<String, T> {
        val json = this.sut.toJson(data, data).toStringJson()
        println(json)
        val back: T = this.sut.toData(json, T::class)
        return Pair(json, back)
    }

    @Test
    fun SimpleName_root() {
        val data = SimpleName("abc")
        val (json, actual) = roundTrip(data)
        assertEquals(data, actual)
    }

    @Test
    fun QualifiedName_root() {
        val data = QualifiedName("a.b.c")
        val (json, actual) = roundTrip(data)
        assertEquals(data, actual)
    }

    @Test
    fun names_as_properties() {
        val data = TestNamedBBB(SimpleName("abc"), QualifiedName("a.b.c"))
        val (json, actual) = roundTrip(data)
        assertEquals(data, actual)
    }

    @Test
    fun list_of_names() {
        val data = listOf(SimpleName("a"), SimpleName("b"))
        val (json, actual) = roundTrip(data)
        assertEquals(data, actual)
    }

}
