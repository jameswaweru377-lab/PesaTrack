package com.kedevjimmy.pesatrack.ui.screens

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Test

/** Guards the approved historic P silhouette, shared by navigation and the launcher. */
class BrownHomeBrandMarkContractTest {
    @Test
    fun homeBrandMarkKeepsTheOriginalPGeometryWithSagePalette() {
        val relativePath = "src/main/res/drawable/ic_pesatrack_home_mark.xml"
        val asset = sequenceOf(File(relativePath), File("app/$relativePath"))
            .firstOrNull { it.isFile }
            ?: error("Shared brand mark is missing")

        val document = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
        }.newDocumentBuilder().parse(asset)
        val paths = document.getElementsByTagName("path")
        assertEquals(3, paths.length)

        val originalGeometry = listOf(
            "M14,38 L14,31 C14,19 23,12 35,12 L61,12 C74,12 83,21 83,35 L83,38 Z",
            "M14,39 C23,48 32,56 42,64 L42,80 C42,84 40,86 36,86 L21,86 C17,86 14,83 14,79 Z",
            "M42,64 C42,51 54,43 83,39 C83,55 72,64 55,64 Z"
        )
        val sageColors = listOf("#315B3C", "#6B9160", "#A9C98C")
        val androidNamespace = "http://schemas.android.com/apk/res/android"
        for (index in originalGeometry.indices) {
            val attributes = paths.item(index).attributes
            assertEquals(originalGeometry[index],
                attributes.getNamedItemNS(androidNamespace, "pathData").nodeValue)
            assertEquals(sageColors[index],
                attributes.getNamedItemNS(androidNamespace, "fillColor").nodeValue)
        }
        val launcher = File(asset.parentFile, "ic_pesatrack_launcher.xml").readText()
        org.junit.Assert.assertTrue(launcher.contains("@drawable/ic_pesatrack_home_mark"))
        assertEquals("100", document.documentElement.getAttributeNS(androidNamespace, "viewportWidth"))
    }
}
