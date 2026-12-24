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

package net.akehurst.kotlin.kserialisation.json

import net.akehurst.kotlin.json.*
import net.akehurst.kotlinx.collections.mutableStackOf
import net.akehurst.kotlinx.komposite.common.DatatypeRegistry
import net.akehurst.kotlinx.komposite.common.KompositeWalker
import net.akehurst.kotlinx.komposite.common.PrimitiveMapper
import net.akehurst.kotlinx.komposite.common.WalkInfo
import net.akehurst.kotlinx.komposite.common.kompositeWalker
import net.akehurst.language.base.api.SimpleName
import net.akehurst.language.types.api.CollectionType
import net.akehurst.language.types.api.TypeInstance
import net.akehurst.language.types.api.TypesDomain
import net.akehurst.language.types.asm.StdLibDefault
import kotlin.reflect.KClass

/** Thrown when a value cannot be converted to or from JSON. */
class KSerialiserJsonException : RuntimeException {
    constructor(message: String) : super(message)
}

/**
 * Converts Kotlin object graphs to and from JSON.
 *
 * The serialiser is driven by a type model held in [registry]. Configure it with [configureFromTypeModel],
 * then register mappings for primitive types (e.g. [registerKotlinStdPrimitives]) and make the classes available
 * to `KotlinxReflect` so that objects can be created when reading.
 *
 * Composite properties are written in full; reference properties are written as `$ref` entries that point to the
 * path, from the root, of an object written elsewhere in the same document (e.g. `{ "$ref" : "#/child" }`).
 * An object met more than once (compared by identity) is written once in full and as a reference elsewhere.
 * Objects for which a registered lookup gives a key are written as `$LOOKUP` entries holding that key.
 *
 * Example:
 * ```
 * val serialiser = KSerialiserJson()
 * serialiser.configureFromTypeModel(typeModel)
 * serialiser.registerKotlinStdPrimitives()
 * serialiser.registry.resolveImports()
 * val text = serialiser.toJson(root, root).toFormattedJsonString("  ", "  ")
 * val copy: MyClass = serialiser.toData(text)
 * ```
 */
class KSerialiserJson() {

    internal val reference_cache = mutableMapOf<Any, List<String>>()

    /** The type model and the primitive, lookup and other mappers used to walk and to re-create objects. */
    val registry = DatatypeRegistry()

    /** Used internally to stop walking the object graph once a reference target has been found. */
    class FoundReferenceException : RuntimeException {
        constructor() : super()
    }

    /** The registry's kotlin Array collection type, with element type Any, or null if the registry has no Array type. */
    private fun arrayTypeOrNull(): TypeInstance? = (registry.findFirstDefinitionOrNull(SimpleName("Array")) as? CollectionType)
        ?.type(listOf(StdLibDefault.AnyType.asTypeArgument))

    /**
     * Computes the path, from [root], of the object [targetValue], as written in the document.
     * Returns a path of the form `$unknown <ClassName>` if the object is not found.
     */
    protected fun calcReferencePath(root: Any, targetValue: Any): List<String> {
        return if (reference_cache.containsKey(targetValue)) {
            reference_cache[targetValue]!!
        } else {
            var resultPath: List<String>? = null //TODO: terminate walking early if result found
            val walker = kompositeWalker<List<String>, Boolean>(registry) {
                singleton { path, info, obj, datatype ->
                    reference_cache[obj] = path
                    if (obj == targetValue) {
                        resultPath = path
                        throw FoundReferenceException()
                        // TODO: find a way to terminate the walk!
                    }
                    WalkInfo(info.up, obj == targetValue)
                }
                collBegin { path, info, coll,type,et ->
                    WalkInfo(info.up, info.acc)
                }
                mapBegin { path, info, map, type, kt,vt ->
                    WalkInfo(info.up, info.acc)
                }
                //               mapEntryValueBegin { key, info, entry ->
                //                   val path = if (key== KompositeWalker.ROOT) info.path else info.path + key.toString()
                //                   WalkInfo(path, info.acc)
                //               }
                objectBegin { path, info, obj, datatype ->
                    reference_cache[obj] = path
                    if (obj == targetValue) {
                        resultPath = path
                        throw FoundReferenceException()
                        // TODO: find a way to terminate the walk!
                    }
                    WalkInfo(info.up, obj == targetValue)
                }
                propertyBegin { path, info, property ->
                    WalkInfo(info.up, info.acc)
                }
                objectRepeat { path, info, obj, datatype, firstPath ->
                    // already walked (and so already written) at firstPath, written here as a reference
                    WalkInfo(info.up, info.acc)
                }
                lookup { path, info, obj, lookupName, key ->
                    // written by its lookup key, not walked
                    WalkInfo(info.up, info.acc)
                }
            }

            try {
                val result = walker.walk(WalkInfo(emptyList(), false), root)
            } catch (e: FoundReferenceException) {

            }
            resultPath ?: listOf("${'$'}unknown ${targetValue::class.simpleName}")
        }
    }

   // fun configureFromKompositeString(kompositeModel: String) {
        //TODO: mappers!
    //    registry.registerFromConfigString(kompositeModel, emptyMap())
   // }
    /**
     * Adds the types of the given type model to [registry].
     * The type model says, for each class, which properties are composite (`CMP`) or references (`REF`),
     * and which constructor parameters are used to create an instance when reading.
     */
    fun configureFromTypeModel(typeModel: TypesDomain) {
        //TODO: mappers!
        registry.registerFromTypeModel(typeModel, emptyMap())
    }

    /**
     * Registers the Kotlin standard library type model and the JSON mappings for its primitive types.
     * `Boolean` and `String` are written as plain JSON values; `Byte`, `Short`, `Int`, `Long`, `Float` and `Double`
     * are written as `$PRIMITIVE` objects so that their exact type is kept.
     */
    fun registerKotlinStdPrimitives() {
        this.registry.registerFromTypeModel(DatatypeRegistry.KOTLIN_STD_MODEL, emptyMap())
        this.registerPrimitive(Boolean::class, { value -> JsonBoolean(value) }, { json -> json.asBoolean().value })
        this.registerPrimitiveAsObject(Byte::class, { value -> JsonNumber(value.toString()) }, { json -> json.asNumber().toByte() })
        this.registerPrimitiveAsObject(Short::class, { value -> JsonNumber(value.toString()) }, { json -> json.asNumber().toShort() })
        this.registerPrimitiveAsObject(Int::class, { value -> JsonNumber(value.toString()) }, { json -> json.asNumber().toInt() })
        this.registerPrimitiveAsObject(Long::class, { value -> JsonNumber(value.toString()) }, { json -> json.asNumber().toLong() })
        this.registerPrimitiveAsObject(Float::class, { value -> JsonNumber(value.toString()) }, { json -> json.asNumber().toFloat() })
        this.registerPrimitiveAsObject(Double::class, { value -> JsonNumber(value.toString()) }, { json -> json.asNumber().toDouble() })
        this.registerPrimitive(String::class, { value -> JsonString(value) }, { json -> json.asString().value })
    }

    /**
     * Registers a mapping for the primitive type [cls], written as the raw JSON value returned by `toJson`.
     * The type must already be declared as a primitive in the type model.
     *
     * @throws KSerialiserJsonException if [cls] is not defined in the type model
     */
    fun <T : Any> registerPrimitive(cls: KClass<T>, toJson: (value: T) -> JsonValue, toPrimitive: (json: JsonValue) -> T) {
        //TODO: check cls is defined as primitive in the datatype registry..maybe auto add it!
        val dt = this.registry.findTypeDeclarationByKClass(cls) ?: throw KSerialiserJsonException("The primitive is not defined in the Komposite configuration")
        this.registry.registerPrimitiveMapper(PrimitiveMapper.create(cls, JsonValue::class, toJson, toPrimitive))
    }

    /**
     * Registers a mapping for the primitive type [cls], written as a `$PRIMITIVE` object
     * with `$class` set to its qualified type name and `$value` set to the JSON value returned by `toJson`.
     * The type must already be declared as a primitive in the type model.
     *
     * @throws KSerialiserJsonException if [cls] is not defined in the type model
     */
    fun <P : Any> registerPrimitiveAsObject(cls: KClass<P>, toJson: (value: P) -> JsonValue, fromJson: (json: JsonValue) -> P) {
        //TODO: check cls is defined as primitive in the datatype registry..maybe auto add it!
        val dt = this.registry.findTypeDeclarationByKClass(cls) ?: throw KSerialiserJsonException("The primitive '${cls.simpleName}' is not defined in the Komposite configuration")
        val toJsonMpr = { value: P ->
            val obj = JsonUnreferencableObject()
            obj.setProperty(JsonDocument.KIND, JsonDocument.ComplexObjectKind.PRIMITIVE.asJsonString)
            obj.setProperty(JsonDocument.CLASS, JsonString(dt.qualifiedName.value))
            obj.setProperty(JsonDocument.VALUE, toJson(value))
            obj
        }
        val toPrimitive = { json: JsonObject ->
            val jsonValue = json.property[JsonDocument.VALUE]!!
            fromJson(jsonValue)
        }
        val mapper = PrimitiveMapper.create(cls, JsonObject::class, toJsonMpr, toPrimitive)
        this.registry.registerPrimitiveMapper(mapper)
    }

    /**
     * Converts [data] to a JSON document.
     *
     * @param root the object that reference paths are computed from; normally the same as [data]
     * @param data the object to write
     * @return the JSON document; use its string conversion functions to get the text
     */
    fun toJson(root: Any, data: Any): JsonDocument {
        this.reference_cache.clear()
        val doc = JsonDocument("json")
        val walker = createWalker(root, doc)
        // with no target type the walker treats a root Array as a List, so give it the Array type
        val rootType = (data as? Array<*>)?.let { arrayTypeOrNull() }
        val result = walker.walk(WalkInfo(emptyList(), JsonNull), data, rootType)
        doc.root = result.acc
        return doc
    }

    /** A walker that converts the values it walks into elements of [doc], with reference paths computed from [root]. */
    private fun createWalker(root: Any, doc: JsonDocument): KompositeWalker<List<String>, JsonValue> {
        val currentObjStack = mutableStackOf<JsonValue>()
        return kompositeWalker<List<String>, JsonValue>(registry) {
            configure {
                ELEMENTS = JsonDocument.ELEMENTS
                ENTRIES = JsonDocument.ENTRIES
                KEY = JsonDocument.KEY
                VALUE = JsonDocument.VALUE
            }
            lookup { path, info, obj, lookupName, key ->
                // an object found, when read, by the key of a registered lookup (e.g. a definition owned by a singleton)
                val json = JsonUnreferencableObject()
                json.setProperty(JsonDocument.KIND, JsonDocument.ComplexObjectKind.LOOKUP.asJsonString)
                json.setProperty(JsonDocument.CLASS, JsonString(lookupName))
                json.setProperty(JsonDocument.VALUE, JsonString(key))
                WalkInfo(info.up, json)
            }
            special { path, info, obj, type ->
                // a special value, e.g. kotlin.Unit (the agl value nothing), written as its agl type, e.g. std.Nothing
                val json = JsonUnreferencableObject()
                json.setProperty(JsonDocument.KIND, JsonDocument.ComplexObjectKind.SPECIAL.asJsonString)
                json.setProperty(JsonDocument.CLASS, JsonString(type.qualifiedName.value))
                WalkInfo(info.up, json)
            }
            nullValue { path, info, t ->
                WalkInfo(info.up, JsonNull)
            }
            primitive { path, info, data, dt, mapper ->
                //TODO: use qualified name when we can!
                val clsName = SimpleName(data::class.simpleName!!)
                val json = (mapper as PrimitiveMapper<Any, JsonValue>?)?.toRaw?.invoke(data)
                    ?: error("Do not know how to convert '${clsName}' to json, did you register its converter")
                WalkInfo(info.up, json)
            }
            valueType { path, info, data, dt, value, mapper ->
                val valuePropType = dt.valueProperty.typeInstance
                val json = when {
                    null != mapper -> (mapper as PrimitiveMapper<Any, JsonValue>).toRaw.invoke(value)
                    // a value that is a collection (e.g. the List<String> of a ReferenceKey) is written as a collection, e.g. a $LIST,
                    // by a walker of its own, so that this walk's record of objects already walked is left as it is
                    value is Collection<*> || value is Map<*, *> || value is Array<*> ->
                        createWalker(root, doc).walk(WalkInfo(path, JsonNull), value, valuePropType).acc
                    else -> error("Do not know how to convert '${valuePropType.typeName}' to json, did you register its converter")
                }

                val obj = JsonUnreferencableObject()
                obj.setProperty(JsonDocument.KIND, JsonDocument.ComplexObjectKind.OBJECT.asJsonString)
                obj.setProperty(JsonDocument.CLASS, JsonString(dt.qualifiedName.value))
                obj.setProperty(JsonDocument.VALUE, json)
                WalkInfo(info.up, obj)
            }
            enum { path, info, data, dt ->
                val value = JsonString(data.name)

                val obj = JsonUnreferencableObject()
                obj.setProperty(JsonDocument.KIND, JsonDocument.ComplexObjectKind.ENUM.asJsonString)
                obj.setProperty(JsonDocument.CLASS, JsonString(dt.qualifiedName.value))
                obj.setProperty(JsonDocument.VALUE, value)
                WalkInfo(info.up, obj)
            }
            reference { path, info, value, property ->
                val refPath = calcReferencePath(root, value)
                val ref = JsonReference(doc, refPath)
                WalkInfo(path, ref)
            }
            objectRepeat { path, info, obj, datatype, firstPath ->
                // the same object (by identity) is only written once, other occurrences are written as a reference to it
                val ref = JsonReference(doc, firstPath)
                WalkInfo(path, ref)
            }
            singleton { path, info, obj, datatype ->
                val json = JsonReferencableObject(doc, path)
                reference_cache[obj] = json.path
                json.setProperty(JsonDocument.KIND, JsonDocument.ComplexObjectKind.SINGLETON.asJsonString)
                json.setProperty(JsonDocument.CLASS, JsonString(datatype.qualifiedName.value))
                WalkInfo(path, json)
            }
            collBegin { path, info, data, dt, et ->
                val elements = JsonArray()
                currentObjStack.push(elements)
                WalkInfo(info.up, elements)
            }
            collElementEnd { path, info, element, et ->
                val elements = currentObjStack.peek() as JsonArray
                elements.addElement(info.acc)
                //val nObj = listObj.withProperty(ELEMENTS, newList)
                //currentObjStack.push(nObj)
                WalkInfo(info.up, elements)
            }
            collEnd { path, info, data, dt, et ->
                // the walker passes an Array as a List, so the collection type says whether it was an Array
                val jsonTypeName = when {
                    dt.name.value == "Array" -> JsonDocument.ComplexObjectKind.ARRAY.asJsonString
                    data is Set<*> -> JsonDocument.ComplexObjectKind.SET.asJsonString
                    data is List<*> -> JsonDocument.ComplexObjectKind.LIST.asJsonString
                    else -> throw KSerialiserJsonException("Unknown type $dt")
                }
                val elements = currentObjStack.pop()
                val setObj = JsonUnreferencableObject()
                setObj.setProperty(JsonDocument.KIND, jsonTypeName)
                //ELEMENT_TYPE to JsonString(type.elementType.qualifiedName), //needed for deserialising empty Arrays
                setObj.setProperty(JsonDocument.ELEMENTS, elements)
                WalkInfo(info.up, setObj)
            }
            mapBegin { path, info, data, dt, kt, vt ->
                val obj = JsonUnreferencableObject()
                obj.setProperty(JsonDocument.KIND, JsonDocument.ComplexObjectKind.MAP.asJsonString)
                obj.setProperty(JsonDocument.ENTRIES, JsonArray())
                currentObjStack.push(obj)
                WalkInfo(info.up, obj)
            }
            mapEntryKeyEnd { path, info, entry, kt, vt ->
                //push key ontostack
                currentObjStack.push(info.acc)
                info
            }
            mapEntryValueEnd { path, info, entry, kt, vt ->
                val meKey = currentObjStack.pop()
                val meValue = info.acc
                val mapObj = currentObjStack.peek() as JsonObject
                val mapElements = (mapObj.property[JsonDocument.ENTRIES] ?: JsonArray()) as JsonArray
                val neEl = JsonUnreferencableObject()
                neEl.setProperty(JsonDocument.KEY, meKey)
                neEl.setProperty(JsonDocument.VALUE, meValue)
                mapElements.addElement(neEl)
                //mapObj.withProperty(ELEMENTS, newMap)
                //currentObjStack.push(nObj)
                WalkInfo(info.up, mapObj)
            }
            mapEnd { path, info, data, dt, kt, vt ->
                val obj = currentObjStack.pop()
                WalkInfo(info.up, obj)
            }
            objectBegin { path, info, obj, datatype ->
                val json = JsonReferencableObject(doc, path)
                reference_cache[obj] = json.path
                json.setProperty(JsonDocument.KIND, JsonDocument.ComplexObjectKind.OBJECT.asJsonString)
                json.setProperty(JsonDocument.CLASS, JsonString(datatype.qualifiedName.value))
                currentObjStack.push(json)
                WalkInfo(path, json)
            }
            objectEnd { path, info, obj, datatype ->
                val obj = currentObjStack.pop()
                WalkInfo(info.up, obj)
            }
            propertyBegin { path, info, property ->
                info
            }
            propertyEnd { path, info, property ->
                val key = path.last()
                val cuObj = currentObjStack.peek() as JsonObject
                cuObj.setProperty(key as String, info.acc)
                //currentObjStack.push(nObj)
                WalkInfo(info.up, cuObj)
            }
        }
    }

    /**
     * Parses [jsonString] as JSON and re-creates the object it describes.
     * The class of each object is taken from its `$class` entry.
     *
     * @param targetKlass the expected class of the result, needed when the root is a `$ARRAY`
     * @return the re-created object, cast to [T]
     */
    fun <T : Any> toData(jsonString: String, targetKlass: KClass<T>? = null): T {
        //TODO: use a bespoke written JSON parser, it will most likely be faster
        val json = Json.process(jsonString)
        val conv = FromJsonConverter(this.registry)
        return conv.convertTo(emptyList(), json.root, targetKlass) as T
    }

}