package com.example

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * Pure JVM verification of Android string resources.
 * Avoids downloading Robolectric Android SDK runtime JARs at test time in CI.
 */
class AppResourcesTest {

  private fun loadStringResources(): Map<String, String> {
    val candidates = listOf(
      File("src/main/res/values/strings.xml"),
      File("app/src/main/res/values/strings.xml"),
    )
    val stringsFile = candidates.firstOrNull { it.exists() }
      ?: error("Could not locate strings.xml in ${candidates.map { it.path }}")

    val factory = DocumentBuilderFactory.newInstance()
    val document = factory.newDocumentBuilder().parse(stringsFile)
    val nodes = document.getElementsByTagName("string")
    val values = LinkedHashMap<String, String>(nodes.length)

    for (i in 0 until nodes.length) {
      val element = nodes.item(i) as? Element ?: continue
      val name = element.getAttribute("name")
      if (name.isNotBlank()) {
        values[name] = element.textContent ?: ""
      }
    }
    return values
  }

  @Test
  fun `app_name resource is defined and valid`() {
    val strings = loadStringResources()
    val appName = strings["app_name"]
    assertNotNull("Expected app_name in strings.xml", appName)
    assertTrue("Expected non-blank app_name", appName!!.isNotBlank())
    assertEquals("InkLift", appName)
    assertTrue("app_name should be 30 characters or fewer", appName.length <= 30)
  }

  @Test
  fun `core editor and settings string resources are non-blank`() {
    val strings = loadStringResources()
    val requiredKeys = listOf(
      "library_title",
      "new_notebook",
      "settings_title",
      "editor_undo",
      "editor_redo",
      "editor_export",
      "editor_new_line",
      "writing_pad_hint_ltr",
      "writing_pad_hint_rtl",
    )

    for (key in requiredKeys) {
      val value = strings[key]
      assertNotNull("Missing required string resource: $key", value)
      assertFalse("String resource must not be blank: $key", value!!.isBlank())
    }
  }
}
