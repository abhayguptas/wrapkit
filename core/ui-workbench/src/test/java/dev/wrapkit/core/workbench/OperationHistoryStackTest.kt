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

    @Test
    fun `undo and redo on empty stack return null and maintain false status flags`() {
        val stack = OperationHistoryStack<String>()
        assertThat(stack.canUndo).isFalse()
        assertThat(stack.canRedo).isFalse()
        assertThat(stack.undo()).isNull()
        assertThat(stack.redo()).isNull()
    }

    @Test
    fun `consecutive duplicate push calls are ignored when state is unchanged`() {
        val stack = OperationHistoryStack<String>()
        stack.reset("state1")
        stack.push("state1")
        assertThat(stack.canUndo).isFalse()

        stack.push("state2")
        stack.push("state2")
        assertThat(stack.undo()).isEqualTo("state1")
        assertThat(stack.canUndo).isFalse()
    }

    @Test
    fun `exceeding maxCapacity evicts oldest entries from undo history`() {
        val stack = OperationHistoryStack<String>(maxCapacity = 2)
        stack.reset("v0")
        stack.push("v1")
        stack.push("v2")
        stack.push("v3")

        assertThat(stack.canUndo).isTrue()
        assertThat(stack.undo()).isEqualTo("v2")
        assertThat(stack.undo()).isEqualTo("v1")
        // "v0" was evicted when maxCapacity=2 was reached
        assertThat(stack.canUndo).isFalse()
        assertThat(stack.undo()).isNull()
    }

    @Test
    fun `reset clears existing undo and redo history and sets new initial state`() {
        val stack = OperationHistoryStack<String>()
        stack.reset("first")
        stack.push("second")
        stack.undo()
        assertThat(stack.canUndo).isFalse()
        assertThat(stack.canRedo).isTrue()

        stack.reset("new_start")
        assertThat(stack.canUndo).isFalse()
        assertThat(stack.canRedo).isFalse()
        assertThat(stack.undo()).isNull()
        assertThat(stack.redo()).isNull()
    }

    @Test
    fun `push without prior reset initializes current state`() {
        val stack = OperationHistoryStack<String>()
        stack.push("first")
        assertThat(stack.canUndo).isFalse()

        stack.push("second")
        assertThat(stack.canUndo).isTrue()
        assertThat(stack.undo()).isEqualTo("first")
    }
}
