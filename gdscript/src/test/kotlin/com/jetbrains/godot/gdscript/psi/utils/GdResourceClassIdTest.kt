package com.jetbrains.godot.gdscript.psi.utils

import com.intellij.codeInsight.lookup.LookupElementPresentation
import com.intellij.openapi.application.runReadActionBlocking
import com.intellij.testFramework.junit5.TestApplication
import com.jetbrains.godot.gdscript.GdModelFixture
import com.jetbrains.godot.gdscript.gdModelFixture
import com.jetbrains.rider.test.annotations.Subsystem
import com.jetbrains.rider.test.annotations.report.ChecklistItems
import com.jetbrains.rider.test.reporting.SubsystemConstants
import gdscript.polySymbols.psi.GdPsiPolySymbolUtil
import gdscript.psi.GdConstDeclTl
import gdscript.psi.utils.GdClassUtil
import gdscript.psi.utils.GdInheritanceUtil
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The class id of a script without `class_name` has one form: the quoted `"res://x.gd"`.
 * Text for the user shows the same form.
 */
@Subsystem(SubsystemConstants.GODOT)
@ChecklistItems(["GDScript/Type inference"])
@TestApplication
class GdResourceClassIdTest {
    private val gd: GdModelFixture by gdModelFixture("gdscript")

    @Test
    fun testOwningClassNameIsQuotedResource() {
        val base = gd.fixture.addFileToProject("base.gd", "extends Node")
        runReadActionBlocking {
            assertEquals("\"res://base.gd\"", GdClassUtil.getOwningClassName(base))
            assertEquals(GdClassUtil.getFullClassId(base), GdClassUtil.getOwningClassName(base))
            assertEquals(GdClassUtil.getFullClassId(base), GdPsiPolySymbolUtil.getOwnerClassId(base))
        }
    }

    @Test
    fun testPreloadReturnTypeIsQuotedResource() {
        gd.fixture.addFileToProject("base.gd", "extends Node")
        val file = gd.fixture.configureByText("test.gd", "const Base = preload(\"base.gd\")")
        runReadActionBlocking {
            val decl = file.firstChild as GdConstDeclTl
            assertEquals("\"res://base.gd\"", decl.returnType)
        }
    }

    @Test
    fun testLeafNameOfResource() {
        assertEquals("\"res://dir/x.gd\"", GdPsiPolySymbolUtil.getLeafName("\"res://dir/x.gd\""))
    }

    @Test
    fun testIsExtendingSelf() {
        val base = gd.fixture.addFileToProject("base.gd", "extends Node")
        runReadActionBlocking {
            assertTrue(GdInheritanceUtil.isExtending(base, GdClassUtil.getOwningClassName(base)))
        }
    }

    @Test
    fun testCompletionTypeTextOfPreloadIsQuotedResource() {
        gd.fixture.addFileToProject("base.gd", "extends Node")
        gd.fixture.configureByText("test.gd", "const Base = preload(\"base.gd\")\n\nfunc f():\n\tBas<caret>")
        val elements = gd.fixture.completeBasic().orEmpty()
        val base = elements.single { it.lookupString == "Base" }
        val presentation = LookupElementPresentation.renderElement(base)
        assertEquals("\"res://base.gd\"", presentation.typeText)
    }

    @Test
    fun testIsExtendingParent() {
        val base = gd.fixture.addFileToProject("base.gd", "extends Node")
        val classId = runReadActionBlocking { GdClassUtil.getOwningClassName(base) }
        val child = gd.fixture.addFileToProject("child.gd", "extends $classId")
        runReadActionBlocking {
            assertTrue(GdInheritanceUtil.isExtending(child, classId))
        }
    }
}
