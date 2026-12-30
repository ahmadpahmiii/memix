@file:OptIn(ExperimentalSerializationApi::class)

package app.memix.core.data

import app.memix.core.model.project.Project
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.descriptors.PolymorphicKind
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.descriptors.SerialKind
import kotlinx.serialization.descriptors.StructureKind
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * A few drafts that together use every part of today's saved format: every field, every kind of item, every enum value. Made from the serializer itself, so a
 * new field or kind is in them without anyone thinking of it. They are drafts the app must be able to read, not ones a person could make.
 */
internal fun everyShape(): List<JsonObject> = EveryShape().variantsOf(Project.serializer().descriptor).map {
    JsonObject((it as JsonObject) + ("schemaVersion" to JsonPrimitive(Project.CURRENT_SCHEMA_VERSION)))
}

private class EveryShape {
    /** Shown in full once already; after that one sample is enough, or lists in lists would make millions. */
    private val shown = mutableSetOf<String>()

    /** What a list of this holds: each kind, each enum value, filled in and left out. */
    fun variantsOf(descriptor: SerialDescriptor): List<JsonElement> = if (descriptor.isNullable) valuesOf(descriptor) + JsonNull else valuesOf(descriptor)

    private fun valuesOf(descriptor: SerialDescriptor): List<JsonElement> = when (val kind = descriptor.kind) {
        PolymorphicKind.SEALED -> once(descriptor) {
            kindsOf(descriptor).flatMap { subtype -> valuesOf(subtype).map { JsonObject(mapOf("type" to JsonPrimitive(subtype.serialName)) + (it as JsonObject)) } }
        }
        StructureKind.CLASS, StructureKind.OBJECT -> if (descriptor.isInline) variantsOf(descriptor.getElementDescriptor(0)) else once(descriptor) { copiesOf(descriptor) }
        StructureKind.LIST -> listOf(JsonArray(variantsOf(descriptor.getElementDescriptor(0))), JsonArray(emptyList()))
        StructureKind.MAP -> listOf(filledMap(descriptor), JsonObject(emptyMap()))
        SerialKind.ENUM -> once(descriptor) { List(descriptor.elementsCount) { JsonPrimitive(descriptor.getElementName(it)) } }
        PrimitiveKind.BOOLEAN -> listOf(JsonPrimitive(true), JsonPrimitive(false))
        PrimitiveKind.STRING -> listOf(JsonPrimitive("Memix ह"))
        PrimitiveKind.FLOAT, PrimitiveKind.DOUBLE -> listOf(JsonPrimitive(0.5))
        is PrimitiveKind -> listOf(JsonPrimitive(1))
        else -> error("No sample for ${descriptor.serialName} ($kind)")
    }

    private fun once(descriptor: SerialDescriptor, all: () -> List<JsonElement>): List<JsonElement> {
        val isFirst = shown.add(descriptor.serialName.removeSuffix("?"))
        return all().let { if (isFirst) it else it.take(1) }
    }

    /** As many copies as the field with the most choices needs. The first has everything filled in; a field that runs out of choices keeps its last. */
    private fun copiesOf(descriptor: SerialDescriptor): List<JsonObject> {
        val fields = (0 until descriptor.elementsCount).associate { descriptor.getElementName(it) to variantsOf(descriptor.getElementDescriptor(it)) }
        return List(fields.values.maxOfOrNull { it.size } ?: 1) { copy -> JsonObject(fields.mapValues { (_, variants) -> variants.getOrElse(copy) { variants.last() } }) }
    }

    /** Every value once, under every key there is when the keys are an enum. */
    private fun filledMap(descriptor: SerialDescriptor): JsonObject {
        val keys = variantsOf(descriptor.getElementDescriptor(0)).map { (it as JsonPrimitive).content }
        val values = variantsOf(descriptor.getElementDescriptor(1))
        return JsonObject(List(maxOf(keys.size, values.size)) { (keys.getOrNull(it) ?: "${keys.last()} $it") to values.getOrElse(it) { values.last() } }.toMap())
    }

    private fun kindsOf(sealed: SerialDescriptor): List<SerialDescriptor> = with(sealed.getElementDescriptor(1)) { List(elementsCount, ::getElementDescriptor) }
}
