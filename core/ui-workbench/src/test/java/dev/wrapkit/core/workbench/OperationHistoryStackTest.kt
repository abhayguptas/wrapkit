package dev.wrapkit.core.workbench

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class OperationHistoryStackTest {

    @Test
    fun `push undo redo maintains deterministic state history`() {
        val stack = OperationHistoryStack<String>(maxCapacity = 3)
        stack.reset("initial")
        assertThat(stack.canUndo).isFalse()
        assertThat(stack.canRedo).isFalse()

        stack.push("step1")
        stack.push("step2")
        assertThat(stack.canUndo).isTrue()
        assertThat(stack.undo()).isEqualTo("step1")
        assertThat(stack.canRedo).isTrue()
        assertThat(stack.undo()).isEqualTo("initial")
        assertThat(stack.canUndo).isFalse()
        assertThat(stack.redo()).isEqualTo("step1")

        // New edit clears redo branch
        stack.push("branch")
        assertThat(stack.canRedo).isFalse()
    }
}
