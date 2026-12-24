/**
 * Copyright (C) 2019 Dr. David H. Akehurst (http://dr.david.h.akehurst.net)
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

package net.akehurst.kotlin.kserialisation.hjson

import net.akehurst.hjson.*
import net.akehurst.kotlinx.reflect.KotlinxReflect
import net.akehurst.language.base.api.SimpleName
import net.akehurst.language.types.builder.typesDomain
import net.akehurst.kotlinx.komposite.common.LookupMapper
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

internal class TestClassAAA(
    internal val prop1: String
) {

    private var _privProp: Int = -1

    var comp: TestClassAAA? = null
    var refr: TestClassAAA? = null

    // a Kotlin property: kotlinx-reflect only treats get/set methods as properties on Java classes
    var prop2: Int
        get() = this._privProp
        set(value) {
            this._privProp = value
        }

    override fun hashCode(): Int {
        return prop1.hashCode()
    }

    override fun equals(other: Any?): Boolean {
        return when (other) {
            is TestClassAAA -> this.prop1 == other.prop1
            else -> false
        }
    }
}

class test_KSerialiser {

    val sut = KSerialiserHJson()

    @BeforeTest
    fun setup() {
        // registers the test classes' members, needed for reflection on JS, wasm and native
        kserialisation_hjson_commonTest.KotlinxReflectForModule.registerUsedClasses()
        this.sut.configureFromTypeModel(
            typesDomain("", true) {
                namespace(" kotlin.time") {
                    primitive("Instant")
                }
                namespace("net.akehurst.kotlin.kserialisation.hjson") {
                    data("TestClassAAA") {
                        constructor_ {
                            parameter(setOf(),"prop1", "String")
                        }
                        propertyOf(setOf(CMP,VAL),"prop1","String")
                        propertyOf(setOf(CMP, VAR),"comp","TestClassAAA")
                        propertyOf(setOf(REF, VAR),"refr","TestClassAAA")
                        propertyOf(setOf(CMP, VAR),"prop2","Integer")
                    }
                }
            }
        )

        this.sut.registerKotlinStdPrimitives()
        this.sut.registerPrimitiveAsObject(Instant::class, //
                { value -> HJsonNumber(value.toEpochMilliseconds().toString()) }, //
                { json -> Instant.fromEpochMilliseconds(json.asNumber().toLong()) }
        )
        KotlinxReflect.registerClass("net.akehurst.kotlin.kserialisation.hjson.TestClassAAA",TestClassAAA::class)
        this.sut.registry.resolveImports()
    }

    @Test
    fun toHJson_Boolean_true() {

        val root = true

        val actual = this.sut.toHJson(root, root)

        val expected = HJsonBoolean(true).toHJsonString("","")

        assertEquals(expected, actual.toHJsonString())
    }

    @Test
    fun toData_Boolean_true() {

        val root = HJsonBoolean(true).toHJsonString("","")

        val actual:Boolean = this.sut.toData(root, Boolean::class)

        val expected = true

        assertEquals(expected, actual)
    }

    @Test
    fun toHJson_Boolean_false() {

        val root = false

        val actual = this.sut.toHJson(root, root)

        val expected = HJsonBoolean(false).toHJsonString("","")

        assertEquals(expected, actual.toHJsonString())
    }

    @Test
    fun toData_Boolean_false() {

        val root = HJsonBoolean(false).toHJsonString("","")

        val actual:Boolean = this.sut.toData(root, Boolean::class)

        val expected = false

        assertEquals(expected, actual)
    }

    @Test
    fun toHJson_Byte_1() {

        assertEquals("Byte", Byte::class.simpleName)
        assertEquals("kotlin.Byte", sut.registry.findTypeDeclarationByKClass(Byte::class)?.qualifiedName?.value)

        val root:Byte = 1.toByte()
        assertEquals("Byte", root::class.simpleName)

        // on JS a Byte is a JS number at runtime, its class is Int, so it is written as a kotlin.Int
        val runtimeTypeName = if (platformKeepsByteTypeAtRuntime) "Byte" else "Int"
        val x:Any = root
        assertEquals(runtimeTypeName, x::class.simpleName) //This needs to pass or rest of test will fail

        val actual = this.sut.toHJson(root, root)

        val dt = sut.registry.findFirstDefinitionOrNull(SimpleName(runtimeTypeName))!!
        assertEquals(runtimeTypeName, dt.name.value)

        val expected = hjson("expected") {
            primitiveObject(dt.qualifiedName.value, root)
        }.toHJsonString()

        assertEquals(expected, actual.toHJsonString())
    }

    @Test
    fun toData_Byte_1() {

        val dt = sut.registry.findFirstDefinitionOrNull(SimpleName("Byte"))!!
        val root = hjson("expected") {
            primitiveObject(dt.qualifiedName.value, 1)
        }.toHJsonString()

        val actual:Byte = this.sut.toData(root, Byte::class)

        val expected = 1.toByte()

        assertEquals(expected, actual)
    }

    @Test
    fun toHJson_Int_1() {

        val root = 1.toInt()

        val actual = this.sut.toHJson(root, root)

        val dt = sut.registry.findFirstDefinitionOrNull(SimpleName("Int"))!!
        val expected = hjson("expected") {
            primitiveObject(dt.qualifiedName.value, root)
        }.toHJsonString()

        assertEquals(expected, actual.toHJsonString())
    }

    @Test
    fun toData_Int_1() {

        val dt = sut.registry.findFirstDefinitionOrNull(SimpleName("Int"))!!
        val root = hjson("expected") {
            primitiveObject(dt.qualifiedName.value, 1)
        }.toHJsonString()

        val actual:Int = this.sut.toData(root, Int::class)

        val expected = 1.toInt()

        assertEquals(expected, actual)
    }

    @Test
    fun toHJson_Long_1() {

        val root = 1.toLong()

        val actual = this.sut.toHJson(root, root)

        val dt = sut.registry.findTypeDeclarationByKClass(Long::class)!!
        val expected = hjson("expected") {
            primitiveObject(dt.qualifiedName.value, root)
        }.toHJsonString()


        assertEquals(expected, actual.toHJsonString())
        // reads back as the same value and type
        val back: Long = this.sut.toData(actual.toHJsonString())
        assertEquals(root, back)
    }

    @Test
    fun toData_Long_1() {

        val dt = sut.registry.findFirstDefinitionOrNull(SimpleName("Long"))!!
        val root = hjson("expected") {
            primitiveObject(dt.qualifiedName.value, 1)
        }.toHJsonString()

        val actual:Long = this.sut.toData(root, Long::class)

        val expected = 1.toLong()

        assertEquals(expected, actual)
    }

    @Test
    fun toHJson_String() {

        val root = "hello world!"

        val actual = this.sut.toHJson(root, root)

        val expected = HJsonString("hello world!").toHJsonString("","")

        assertEquals(expected, actual.toHJsonString())
    }

    @Test
    fun toData_String() {

        val root = "\"hello\""

        val actual:String = this.sut.toData(root, String::class)

        val expected = "hello"

        assertEquals(expected, actual)
    }

    @Test
    fun toHJson_String_with_quotes() {

        val root = "hello \"world!\""

        val actual = this.sut.toHJson(root, root)

        val expected = "hello \\\"world!\\\""

        assertEquals(expected, actual.toHJsonString())
    }

    @Test
    fun toData_String_with_quotes() {

        val root = "\"hello \\\"world!\\\"\""

        val actual:String = this.sut.toData(root, String::class)

        val expected = "hello \\\"world!\\\""

        assertEquals(expected, actual)
    }

    @Test
    fun toHJson_String_with_linebreak() {

        val root = """
            hello
            world!
        """.trimIndent()

        val actual = this.sut.toHJson(root, root)

        val expected = "'''hello\nworld!'''"

        assertEquals(expected, actual.toHJsonString())
    }

    @Test
    fun toData_String_with_linebreak() {

        val root = "'''hello\nworld!'''"

        val actual:String = this.sut.toData(root, String::class)

        val expected = """
            hello
            world!
        """.trimIndent()

        assertEquals(expected, actual)
    }

    @Test
    fun toHJson_Instant() {

        val now = Clock.System.now()
        val root = now

        val actual = this.sut.toHJson(root, root)

        val dt = sut.registry.findTypeDeclarationByKClass(Instant::class)!!

        val expected = hjson("expected") {
            primitiveObject(dt.qualifiedName.value, now.toEpochMilliseconds())
        }.toHJsonString()

        assertEquals(expected, actual.toHJsonString())
        // reads back as the same value and type
        val back: Instant = this.sut.toData(actual.toHJsonString())
        assertEquals(root.toEpochMilliseconds(), back.toEpochMilliseconds())
    }

    @Test
    fun toData_Instant() {

        val now = Clock.System.now()
        val dt = sut.registry.findFirstDefinitionOrNull(SimpleName("Instant"))!!
        val root = hjson("expected") {
            primitiveObject(dt.qualifiedName.value, now.toEpochMilliseconds())
        }.toHJsonString()

        val actual: Instant = this.sut.toData(root, Instant::class)

        // Instant is written as epoch milliseconds, so anything finer is not kept
        val expected = Instant.fromEpochMilliseconds(now.toEpochMilliseconds())

        assertEquals(expected, actual)
    }

    @Test
    fun toHJson_Array_empty_Int() {

        val root = emptyArray<Int>()

        val actual = this.sut.toHJson(root, root)

        val expected = hjson("expected") {
            arrayObject {

            }
        }.toHJsonString()
        assertEquals(expected, actual.toHJsonString())
    }

    @Test
    fun toData_Array_empty_Int() {

        val root = hjson("expected") {
            arrayObject {

            }
        }.toHJsonString()

        val actual = this.sut.toData(root, Array::class) as Array<Any>

        val expected = emptyArray<Int>()

        assertTrue(expected contentEquals actual)
    }

    @Test
    fun toHJson_Array() {

        val root = arrayOf<Any>(1, true, "hello")

        val actual = this.sut.toHJson(root, root)

        val expected = hjson("expected") {
            arrayObject {
                primitiveObject("kotlin.Int", 1)
                boolean(true)
                string("hello")
            }
        }.toHJsonString()

        assertEquals(expected, actual.toHJsonString())
    }

    @Test
    fun toData_Array() {

        val root = hjson("expected") {
            arrayObject {
                primitiveObject("kotlin.Int", 1)
                boolean(true)
                string("hello")
            }
        }.toHJsonString()

        val actual = this.sut.toData(root, Array::class) as Array<Any>

        val expected = arrayOf<Any>(1, true, "hello")

        assertTrue(expected contentEquals actual)
    }


    @Test
    fun toHJson_Unit_is_special_value_Nothing() {
        // kotlin.Unit is the agl value nothing (ObjectGraphAccessorMutator.nothing()), of the special type std.Nothing
        val root = listOf(1, Unit, "hello")

        val str = this.sut.toHJson(root, root).toHJsonString()

        assertTrue(str.contains("\$SPECIAL") && str.contains("std.Nothing"), str)
        val actual: List<Any> = this.sut.toData(str)
        assertEquals(root, actual)
    }

    @Test
    fun toHJson_List() {

        val root = listOf(1, true, "hello")

        val actual = this.sut.toHJson(root, root)

        val expected = hjson("expected") {
            listObject {
                primitiveObject("kotlin.Int", 1)
                boolean(true)
                string("hello")
            }
        }.toHJsonString()

        assertEquals(expected, actual.toHJsonString())
    }

    @Test
    fun toData_List() {

        val root = hjson("expected") {
            listObject {
                primitiveObject("kotlin.Int", 1)
                boolean(true)
                string("hello")
            }
        }.toHJsonString()

        val actual:List<Any> = this.sut.toData(root, List::class) as List<Any>

        val expected = listOf(1, true, "hello")

        assertEquals(expected, actual)
    }


    @Test
    fun toHJson_Set() {

        val root = setOf(1, true, "hello")

        val actual = this.sut.toHJson(root, root)

        val expected = hjson("expected") {
            setObject {
                primitiveObject("kotlin.Int", 1)
                boolean(true)
                string("hello")
            }
        }.toHJsonString()

        assertEquals(expected, actual.toHJsonString())
    }

    @Test
    fun toData_Set() {

        val root = hjson("expected") {
            setObject {
                primitiveObject("kotlin.Int", 1)
                boolean(true)
                string("hello")
            }
        }.toHJsonString()

        val actual:Set<Any> = this.sut.toData(root, Set::class) as Set<Any>

        val expected = setOf(1, true, "hello")

        assertEquals(expected, actual)
    }

    @Test
    fun toHJson_Map() {

        val root = mapOf("a" to 1, "b" to true, "c" to "hello")

        val actual = this.sut.toHJson(root, root)

        val expected = hjson("expected") {
            mapObject {
                entry({ string("a") }) { primitiveObject("kotlin.Int", 1) }
                entry({ string("b") }) { boolean(true) }
                entry({ string("c") }) { string("hello") }
            }
        }.toHJsonString()

        assertEquals(expected, actual.toHJsonString())
    }

    @Test
    fun toData_Map() {

        val root = hjson("expected") {
            mapObject {
                entry({ string("a") }) { primitiveObject("kotlin.Int", 1) }
                entry("b", true)
                entry("c", "hello")
            }
        }.toHJsonString()

        val actual:Map<String,Any> = this.sut.toData(root, Map::class) as Map<String, Any>

        val expected = mapOf("a" to 1, "b" to true, "c" to "hello")

        assertEquals(expected, actual)
    }

    @Test
    fun toHJson_A() {

        val root = TestClassAAA("1: hello")
        root.prop2 = 5
        val dtA = sut.registry.findFirstDefinitionOrNull(SimpleName("TestClassAAA"))!!

        val actual = this.sut.toHJson(root, root)

        val expected = hjson("expected") {
            objectReferenceable(dtA.qualifiedName.value) {
                property("prop1", "1: hello")
                property("comp", null)
                property("prop2") {
                    primitiveObject("kotlin.Int", 5)
                }
                property("refr", null)
            }
        }.toHJsonString()

        assertEquals(expected, actual.toHJsonString())
    }

    @Test
    fun toData_A() {

        val dtA = sut.registry.findFirstDefinitionOrNull(SimpleName("TestClassAAA"))!!

        val json = hjson("expected") {
            objectReferenceable(dtA.qualifiedName.value) {
                property("prop1", "hello")
                property("prop2") {
                    primitiveObject("kotlin.Int", 5)
                }
            }
        }.toHJsonString()

        val actual:TestClassAAA = this.sut.toData(json, TestClassAAA::class)

        val expected = TestClassAAA("hello")

        assertEquals(expected, actual)
    }

    @Test
    fun toHJson_A_2() {

        val root = TestClassAAA("1: hello")
        root.prop2 = 5
        root.comp = TestClassAAA("1.3")
        root.comp?.refr = root
        val dtA = sut.registry.findFirstDefinitionOrNull(SimpleName("TestClassAAA"))!!

        val actual = this.sut.toHJson(root, root)

        val expected = hjson("expected") {
            objectReferenceable(dtA.qualifiedName.value) {
                property("prop1", "1: hello")
                property("comp") {
                    objectReferenceable(dtA.qualifiedName.value) {
                        property("prop1", "1.3")
                        property("comp", null)
                        property("prop2") {
                            primitiveObject("kotlin.Int", -1)
                        }
                        property("refr") {
                            reference("/")
                        }
                    }
                }
                property("prop2") {
                    primitiveObject("kotlin.Int", 5)
                }
                property("refr", null)
            }
        }.toHJsonString()

        assertEquals(expected, actual.toHJsonString())
    }

    @Test
    fun toData_A_2() {

        val dtA = sut.registry.findFirstDefinitionOrNull(SimpleName("TestClassAAA"))!!

        val json = hjson("expected") {
            objectReferenceable(dtA.qualifiedName.value) {
                property("prop1", "1: hello")
                property("comp") {
                    objectReferenceable(dtA.qualifiedName.value) {
                        property("prop1", "1.3")
                        property("prop3", null)
                        property("refr") {
                            reference("#/")
                        }
                        property("prop2") {
                            primitiveObject("kotlin.Int", -1)
                        }
                    }
                }
                property("prop4", null)
                property("prop2") {
                    primitiveObject("kotlin.Int", 5)
                }
            }
        }.toHJsonString()

        val actual:TestClassAAA = this.sut.toData(json, TestClassAAA::class)

        val expected = TestClassAAA("1: hello")
        expected.prop2 = 5
        expected.comp = TestClassAAA("1.3")
        expected.comp?.refr = expected

        assertEquals(expected, actual)
        assertEquals(expected.prop2, actual.prop2)
        assertEquals(expected.comp, actual.comp)
        assertEquals(expected.comp?.prop2, actual.comp?.prop2)
        assertEquals(expected.comp?.comp, actual.comp?.comp)
        assertEquals(expected.comp?.refr, actual.comp?.refr)
        assertEquals(expected.refr, actual.refr)
    }

    @Test
    fun toHJson_same_object_twice_is_written_once() {
        // an object met more than once (by identity) is written in full once, and as a reference elsewhere
        val shared = TestClassAAA("shared")
        val root = listOf(shared, shared)

        val str = this.sut.toHJson(root, root).toHJsonString()

        assertEquals(1, Regex("shared").findAll(str).count(), str)
        val actual: List<TestClassAAA> = this.sut.toData(str)
        assertEquals(2, actual.size)
        assertTrue(actual[0] === actual[1], "expected the same instance")
    }

    @Test
    fun toHJson_equal_but_distinct_objects_are_both_written() {
        // objects are compared by identity, not by equals
        val root = listOf(TestClassAAA("same"), TestClassAAA("same"))

        val str = this.sut.toHJson(root, root).toHJsonString()

        assertEquals(2, Regex("same").findAll(str).count(), str)
        val actual: List<TestClassAAA> = this.sut.toData(str)
        assertEquals(2, actual.size)
        assertTrue(actual[0] !== actual[1], "expected distinct instances")
    }

    @Test
    fun toHJson_registered_lookup_writes_key_and_reads_existing_object() {
        // an object a registered lookup gives a key for is written by that key, and found again by it
        val known = TestClassAAA("known-value")
        this.sut.registry.registerLookup(LookupMapper(
            name = "known",
            toKey = { v -> if (v === known) "the-known-one" else null },
            fromKey = { k -> if (k == "the-known-one") known else null }
        ))
        val root = listOf(known, TestClassAAA("other"))

        val str = this.sut.toHJson(root, root).toHJsonString()

        assertTrue(str.contains("\$LOOKUP") && str.contains("the-known-one") && !str.contains("known-value"), str)
        val actual: List<TestClassAAA> = this.sut.toData(str)
        assertTrue(actual[0] === known, "expected the registered instance")
        assertEquals("other", actual[1].prop1)
    }
}
