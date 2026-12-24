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
import net.akehurst.kotlinx.utils.ReferenceKey
import net.akehurst.language.types.api.PropertyCharacteristic.*
import net.akehurst.language.types.asm.StdLibDefault
import net.akehurst.language.types.builder.typesDomain
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

data class TestKeyedCCC(
    val key: ReferenceKey,
    val keys: List<ReferenceKey>
)

/**
 * Round trips of value types whose value is a collection, e.g. kotlinx-utils' ReferenceKey, whose value is a List<String>.
 * The value is written as a collection (a $LIST) under the value type's $value.
 */
class test_ValueTypeCollections {

    private val sut = KSerialiserJson()

    @BeforeTest
    fun setup() {
        this.sut.registerKotlinStdPrimitives()
        this.sut.configureFromTypeModel(typesDomain("test", true, listOf(StdLibDefault)) {
            namespace("net.akehurst.kotlinx.utils", listOf("std")) {
                value("ReferenceKey", ReferenceKey::class) {
                    constructor_ {
                        parameter(setOf(VAL), "part", "List") { typeArgument("String") }
                        // reflection finds two constructors that accept a List (the vararg one too), so give the one to use
                        execution { args -> ReferenceKey(args[0] as List<String>) }
                    }
                }
            }
            namespace("net.akehurst.kotlin.kserialisation.json.test", listOf("std", "net.akehurst.kotlinx.utils")) {
                data("TestKeyedCCC") {
                    constructor_ {
                        parameter(setOf(), "key", "ReferenceKey")
                        parameter(setOf(), "keys", "List") { typeArgument("ReferenceKey") }
                    }
                    propertyOf(setOf(CMP, VAL), "key", "ReferenceKey")
                    propertyOf(setOf(CMP, VAL), "keys", "List") { typeArgument("ReferenceKey") }
                }
            }
        })
        // kotlinx-reflect constructs the objects when reading, on every platform
        KotlinxReflect.registerClass("net.akehurst.kotlinx.utils.ReferenceKey", ReferenceKey::class)
        KotlinxReflect.registerClass("net.akehurst.kotlin.kserialisation.json.test.TestKeyedCCC", TestKeyedCCC::class)
        this.sut.registry.resolveImports()
    }

    private inline fun <reified T : Any> roundTrip(data: T): Pair<String, T> {
        val json = this.sut.toJson(data, data).toStringJson()
        println(json)
        val back: T = this.sut.toData(json, T::class)
        return Pair(json, back)
    }

    @Test
    fun ReferenceKey_root() {
        val data = ReferenceKey(listOf("a", "b", "c"))
        val (json, actual) = roundTrip(data)
        assertTrue(json.contains("\"\$value\":{\"\$kind\":\"\$LIST\""), json)
        assertEquals(data, actual)
    }

    @Test
    fun ReferenceKey_empty() {
        val data = ReferenceKey(emptyList())
        val (json, actual) = roundTrip(data)
        assertEquals(data, actual)
    }

    @Test
    fun ReferenceKey_as_properties() {
        val data = TestKeyedCCC(ReferenceKey(listOf("a")), listOf(ReferenceKey(listOf("x", "y")), ReferenceKey(listOf("x", "y")), ReferenceKey(listOf("a.b"))))
        val (json, actual) = roundTrip(data)
        assertEquals(data, actual)
    }

    @Test
    fun list_of_ReferenceKey() {
        val data = listOf(ReferenceKey(listOf("a", "b")), ReferenceKey(listOf("c")))
        val (json, actual) = roundTrip(data)
        assertEquals(data, actual)
    }

}
