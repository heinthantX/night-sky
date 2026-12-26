package app.nightsky.look

import app.nightsky.core.Sleepy
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/** The files tools/icons.mjs wrote, checked against the Kotlin that draws the same icons. */
class IconPackTest {
    private val main = File("src/main")

    private fun elements(file: File, tag: String): List<Element> {
        val nodes = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).getElementsByTagName(tag)
        return List(nodes.length) { nodes.item(it) as Element }
    }

    /** A generated pack and the lists it was made from. */
    private class Pack(val root: File, val lists: List<File>)

    private val tools = File("tools")
    private val local = File("local")

    /** The public pack, plus the merged one when this machine has look/local. */
    private val packs = listOfNotNull(
        Pack(main, listOf(tools)),
        Pack(local, listOf(tools, local)).takeIf { local.isDirectory },
    )

    private fun lines(pack: Pack, name: String) =
        pack.lists.flatMap { File(it, name).readLines() }.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }

    private fun items(pack: Pack) = elements(File(pack.root, "res/xml/appfilter.xml"), "item")
        .associate { it.getAttribute("component").removePrefix("ComponentInfo{").removeSuffix("}") to it.getAttribute("drawable") }

    @Test fun everyListedComponentHasAnIconThatSleepsAsTheAppDoes() = packs.forEach { pack ->
        val listed = lines(pack, "components.txt").map {
            val (pkg, cls) = it.split('/')
            pkg + "/" + if (cls.startsWith(".")) pkg + cls else cls
        }
        val items = items(pack)
        assertTrue(listed.isNotEmpty())
        assertEquals(listed.toSet(), items.keys)
        val categorised = lines(pack, "sleeping.txt").toSet()
        items.forEach { (component, drawable) ->
            val pkg = component.substringBefore('/')
            // Category 2 is video, as Android would report for the apps in sleeping.txt.
            val asleep = Sleepy.byDefault(pkg, if (pkg in categorised) 2 else -1, false)
            val expected = "ic_" + IconData.nameFor(pkg, "") + if (asleep) "_sleep" else ""
            assertEquals(component, expected, drawable)
        }
    }

    @Test fun bothAppfiltersAreTheSame() = packs.forEach {
        assertEquals(File(it.root, "res/xml/appfilter.xml").readText(), File(it.root, "assets/appfilter.xml").readText())
    }

    @Test fun vectorsHoldExactlyTheDotsTheAppDraws() = packs.forEach { pack ->
        val listed = elements(File(pack.root, "res/xml/drawable.xml"), "item").map { it.getAttribute("drawable") }
        assertTrue(listed.containsAll(items(pack).values))
        val circle = Regex("M([\\d.]+),([\\d.]+)a([\\d.]+),")
        for (id in listed) {
            // A merged pack keeps only its extra drawables; the rest come from the public one.
            val file = File(pack.root, "res/drawable/$id.xml").takeIf { it.exists() } ?: File(main, "res/drawable/$id.xml")
            val drawn = elements(file, "path").flatMap { path ->
                val color = path.getAttribute("android:fillColor").removePrefix("#").toInt(16) or (0xFF shl 24)
                circle.findAll(path.getAttribute("android:pathData")).map {
                    val (left, y, r) = it.destructured
                    AppIcon.Dot(left.toFloat() + r.toFloat(), y.toFloat(), r.toFloat(), color)
                }.toList()
            }
            val expected = AppIcon.dots(id.removePrefix("ic_").removeSuffix("_sleep"), id.endsWith("_sleep"))
            assertEquals(id, expected.size, drawn.size)
            expected.zip(drawn).forEach { (e, d) ->
                assertEquals(id, e.color, d.color)
                assertEquals(id, e.x, d.x, .01f)
                assertEquals(id, e.y, d.y, .01f)
                assertEquals(id, e.r, d.r, .01f)
            }
        }
    }
}
