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

package net.akehurst.hjson

import kotlin.test.Test
import kotlin.test.assertEquals

// Regression tests for https://github.com/dhakehurst/net.akehurst.kotlin.kserialisation/issues/1
// - nested arrays failed to parse when the value spanned multiple lines
// - a trailing comma inside an array failed to parse
// Both parse from v2.3.21 onwards (grammar changed in 13f5071); these pin that behaviour.
class test_HJson_issue_1 {

    @Test
    fun `nested array on its own line parses`() {
        val text = "{\n    myarray: [[\"One\"]]\n}"
        assertEquals("""{"myarray":[["One"]]}""", HJson.process(text).root.toJsonString())
    }

    @Test
    fun `inline nested array parses`() {
        val text = """ { myarray: [["One"]] } """
        assertEquals("""{"myarray":[["One"]]}""", HJson.process(text).root.toJsonString())
    }

    @Test
    fun `trailing comma in nested array parses`() {
        val text = """{ myarray: [["One"],] }"""
        assertEquals("""{"myarray":[["One"]]}""", HJson.process(text).root.toJsonString())
    }
}
