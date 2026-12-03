package dev.wrapkit.core.catalog

import com.google.common.truth.Truth.assertThat
import dev.wrapkit.core.model.ResourcePolicy
import dev.wrapkit.core.model.ToolCategory
import dev.wrapkit.core.model.ToolDefinition
import dev.wrapkit.core.model.ToolEngine
import dev.wrapkit.core.model.ToolExecutionContext
import dev.wrapkit.core.model.ToolInput
import dev.wrapkit.core.model.ToolOutput
import dev.wrapkit.core.model.ToolResult
import dev.wrapkit.core.model.ValidationResult
import dev.wrapkit.core.model.WorkspaceArchetype
import dev.wrapkit.core.model.WrapKitFileType
import kotlinx.collections.immutable.persistentSetOf
import org.junit.Test

class ToolRegistryTest {

    private fun fakeEngine(
        id: String,
        title: String,
        primary: ToolCategory,
        cats: Set<ToolCategory> = setOf(primary),
        acceptsFiles: Boolean = false,
        acceptsMulti: Boolean = false,
        inputs: Set<WrapKitFileType> = setOf(WrapKitFileType.TEXT),
    ): ToolEngine<ToolInput, ToolOutput.TextResult> = object : ToolEngine<ToolInput, ToolOutput.TextResult> {
        override val definition = ToolDefinition(
            id = id,
            title = title,
            subtitle = "Test tool",
            primaryCategory = primary,
            categories = persistentSetOf(*cats.toTypedArray()),
            acceptedInputTypes = persistentSetOf(*inputs.toTypedArray()),
            archetype = WorkspaceArchetype.TRANSFORM_STUDIO,
            acceptsFiles = acceptsFiles,
            acceptsMultipleFiles = acceptsMulti,
        )

        override suspend fun validate(input: ToolInput, policy: ResourcePolicy) = ValidationResult.Valid
        override suspend fun execute(input: ToolInput, context: ToolExecutionContext) =
            ToolResult.Success(ToolOutput.TextResult("ok"))
    }

    @Test
    fun `cross listed tool is counted per category without duplicating definitions`() {
        val registry = ToolRegistry(
            listOf(
                fakeEngine(
                    id = "exif-privacy",
                    title = "EXIF Privacy",
                    primary = ToolCategory.IMAGES,
                    cats = setOf(ToolCategory.IMAGES, ToolCategory.SECURITY),
                    acceptsFiles = true,
                    inputs = setOf(WrapKitFileType.IMAGE),
                ),
            ),
        )
        assertThat(registry.definitions).hasSize(1)
        assertThat(registry.countForCategory(ToolCategory.IMAGES)).isEqualTo(1)
        assertThat(registry.countForCategory(ToolCategory.SECURITY)).isEqualTo(1)
    }

    @Test
    fun `suggestForFiles filters multi-file capability cleanly`() {
        val registry = ToolRegistry(
            listOf(
                fakeEngine("img-comp", "Compress", ToolCategory.IMAGES, acceptsFiles = true, acceptsMulti = false, inputs = setOf(WrapKitFileType.IMAGE)),
                fakeEngine("img-pdf", "Images to PDF", ToolCategory.PDF, acceptsFiles = true, acceptsMulti = true, inputs = setOf(WrapKitFileType.IMAGE)),
            ),
        )
        assertThat(registry.suggestForFiles(setOf(WrapKitFileType.IMAGE), 1)).hasSize(2)
        assertThat(registry.suggestForFiles(setOf(WrapKitFileType.IMAGE), 3).map { it.id })
            .containsExactly("img-pdf")
    }
}
