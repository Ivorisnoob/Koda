package com.ivor.ivormusic.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What a user would lose if it were wrong: the shader they had before there
 * could be several, the ones they have now, and a file somebody sent them.
 */
class CustomVideoShaderTest {

    private val written = "void main() { gl_FragColor = vec4(1.0); }"
    private val untouched = VideoShaderCustomization.DEFAULT_CUSTOM_SHADER

    private fun resolve(
        list: String? = null,
        old: String? = null,
        layers: String = "",
        looks: List<SavedShaderLook> = emptyList()
    ) = resolveCustomShaders(list, old, ShaderLayer.decode(layers), looks)

    private fun look(layers: String) = SavedShaderLook(
        id = "look", name = "Mine", layers = ShaderLayer.decode(layers),
        sharpness = 0f, contrast = 1.1f, brightness = 0f, saturation = 1f
    )

    // ---- the single shader of older versions

    @Test
    fun `the old custom shader becomes the first and stays on the picture`() {
        val found = resolve(old = written, layers = "custom@1.0")
        val shader = found.shaders.single()
        assertEquals(CustomVideoShader.LEGACY_ID, shader.id)
        assertEquals(written, shader.source)
        assertTrue(shader.isUsable)
        assertEquals(listOf(ShaderLayer.custom(shader.id)), found.layers)
    }

    @Test
    fun `an old shader that was not on is kept and does not come on`() {
        val found = resolve(old = written, layers = "vivid@0.5")
        assertEquals(written, found.shaders.single().source)
        assertEquals(listOf(ShaderLayer(VideoShaderPreset.VIVID, 0.5f)), found.layers)
    }

    @Test
    fun `the untouched example is only a shader if it was being used`() {
        assertTrue(resolve(old = untouched, layers = "vivid@1.0").shaders.isEmpty())
        assertTrue(resolve(old = null).shaders.isEmpty())
        assertEquals(untouched, resolve(old = untouched, layers = "custom@1.0").shaders.single().source)
        assertEquals(untouched, resolve(old = null, layers = "custom@1.0").shaders.single().source)
    }

    @Test
    fun `a saved look and a stack that named the old shader still draw it`() {
        val found = resolve(old = written, layers = "film@0.7;custom@1.0", looks = listOf(look("custom@1.0;vhs@0.4")))
        val id = found.shaders.single().id
        assertEquals(listOf(ShaderLayer(VideoShaderPreset.FILM, 0.7f), ShaderLayer.custom(id)), found.layers)
        assertEquals(
            listOf(ShaderLayer.custom(id), ShaderLayer(VideoShaderPreset.VHS, 0.4f)),
            found.looks.single().layers
        )
    }

    @Test
    fun `once there is a list the old key brings nothing back`() {
        assertTrue(resolve(list = "[]", old = written).shaders.isEmpty())
        val list = encodeCustomShaders(listOf(CustomVideoShader("a", "A", "one")))
        assertEquals(listOf("a"), resolve(list = list, old = written, layers = "custom@1.0#a").shaders.map { it.id })
    }

    @Test
    fun `a shader applied by an older version after a downgrade is matched by its text or added`() {
        val list = encodeCustomShaders(
            listOf(CustomVideoShader("custom", "First", "one"), CustomVideoShader("b", "B", "two"))
        )
        val matched = resolve(list = list, old = "two", layers = "custom@1.0")
        assertEquals("b", matched.layers.single().customId)
        assertEquals(2, matched.shaders.size)

        val added = resolve(list = list, old = written, layers = "custom@1.0")
        assertEquals(3, added.shaders.size)
        assertEquals(written, added.shaders.first { it.id == added.layers.single().customId }.source)
        // Read again before anything is stored, it has to be the same one.
        assertEquals(added, resolve(list = list, old = written, layers = "custom@1.0"))
    }

    @Test
    fun `an older version reads a stored custom layer as its one custom shader`() {
        // The parsing it shipped with: the look up to '@', any strength it cannot read as full.
        val part = ShaderLayer.encode(listOf(ShaderLayer.custom("some-id")))
        assertEquals("custom", part.substringBefore('@'))
        assertNull(part.substringAfter('@', "").toFloatOrNull())
    }

    // ---- storage

    @Test
    fun `shaders survive the stored form`() {
        val shaders = listOf(
            CustomVideoShader("a", "Warm \"quoted\" \u6696\u304B\u3044", "line one\n\tline two // \\ é\n"),
            CustomVideoShader("b", "Half done", "", draft = "void main("),
            CustomVideoShader("c", "", written, draft = "$written // more")
        )
        assertEquals(shaders, decodeCustomShaders(encodeCustomShaders(shaders)))
    }

    @Test
    fun `one unreadable entry does not take the rest`() {
        val stored = """[3, {"name":"no id","source":"x"}, {"id":"a","name":"A","source":"x"}, {"id":"empty"}]"""
        assertEquals(listOf("a"), decodeCustomShaders(stored).map { it.id })
        assertTrue(decodeCustomShaders("not json").isEmpty())
    }

    @Test
    fun `layers keep which shader and what strength`() {
        val layers = listOf(
            ShaderLayer(VideoShaderPreset.FILM, 0.7f),
            ShaderLayer(VideoShaderPreset.CUSTOM, 0.4f, "a"),
            ShaderLayer.custom("b")
        )
        assertEquals(layers, ShaderLayer.decode(ShaderLayer.encode(layers)))
    }

    @Test
    fun `a draft is never drawn`() {
        val list = encodeCustomShaders(listOf(CustomVideoShader("a", "A", "", draft = "x")))
        assertTrue(resolve(list = list, layers = "custom@1.0#a").layers.isEmpty())
        assertTrue(resolve(list = list, layers = "custom@1.0#gone").layers.isEmpty())
    }

    @Test
    fun `deleting a shader takes it off the picture and out of saved looks`() {
        val before = VideoShaderCustomization(
            masterEnabled = true,
            layers = ShaderLayer.decode("film@1.0;custom@1.0#a"),
            customShaders = listOf(CustomVideoShader("a", "A", "x"), CustomVideoShader("b", "B", "y")),
            savedLooks = listOf(
                look("film@1.0;custom@1.0#a").copy(id = "both"),
                look("custom@1.0#a").copy(id = "only"),
                look("custom@1.0#b").copy(id = "other")
            )
        )
        assertEquals(2, before.looksUsing("a"))
        val after = before.withoutShader("a")
        assertEquals(listOf(ShaderLayer(VideoShaderPreset.FILM)), after.layers)
        assertEquals(listOf("both", "other"), after.savedLooks.map { it.id })
        assertEquals(0, after.looksUsing("a"))
    }

    // ---- text and files

    @Test
    fun `a shader comes back from its own text unchanged`() {
        val source = "\n// my notes\nprecision highp float;\n$written\n"
        val text = CustomShaderText.format("Warm vignette", source)
        assertEquals(CustomShaderText.Parsed("Warm vignette", source), CustomShaderText.parse(text))
        // A chat or an editor on Windows changes the line ends and nothing else.
        assertEquals(
            CustomShaderText.Parsed("Warm vignette", source),
            CustomShaderText.parse(text.replace("\n", "\r\n"))
        )
    }

    @Test
    fun `a plain shader file is named after the file`() {
        val file = CustomShaderText.parseFile(written.toByteArray(), "Old TV.v2.frag")
        assertEquals(CustomShaderText.Import.Shader("Old TV.v2", written), file)
        assertEquals(
            CustomShaderText.Import.Shader(null, written),
            CustomShaderText.parseFile(written.toByteArray(), null)
        )
    }

    @Test
    fun `a name in somebody else's opening comment is read and left there`() {
        val source = "// Title: Glow\n// by someone\n$written"
        assertEquals(CustomShaderText.Import.Shader("Glow", source), CustomShaderText.parseFile(source.toByteArray(), "x.glsl"))
    }

    @Test
    fun `other encodings are read`() {
        fun source(bytes: ByteArray) =
            (CustomShaderText.parseFile(bytes, null) as CustomShaderText.Import.Shader).source
        val text = "// caf\u00E9\n$written"
        assertEquals(text, source(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + text.toByteArray()))
        assertEquals(text, source(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + text.toByteArray(Charsets.UTF_16LE)))
        assertEquals(text, source(byteArrayOf(0xFE.toByte(), 0xFF.toByte()) + text.toByteArray(Charsets.UTF_16BE)))
        assertEquals(text, source(text.toByteArray(Charsets.ISO_8859_1)))
    }

    @Test
    fun `files that hold no shader are refused`() {
        val png = byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 13, 10, 26, 10, 0, 0)
        assertEquals(CustomShaderText.Import.NotText, CustomShaderText.parseFile(png, "a.glsl"))
        assertEquals(CustomShaderText.Import.NotText, CustomShaderText.parseFile(ByteArray(0), "a.glsl"))
        assertEquals(CustomShaderText.Import.NotText, CustomShaderText.parseFile("  \n ".toByteArray(), "a.glsl"))
        val long = "x".repeat(CustomVideoShader.MAX_SOURCE_LENGTH + 1).toByteArray()
        assertEquals(CustomShaderText.Import.TooLarge, CustomShaderText.parseFile(long, "a.glsl"))
        assertEquals(
            CustomShaderText.Import.TooLarge,
            CustomShaderText.parseFile(ByteArray(CustomShaderText.MAX_FILE_BYTES + 1), "a.glsl")
        )
    }

    @Test
    fun `names are cleaned and cut without splitting a character`() {
        assertEquals("a b", CustomVideoShader.cleanName(" a\n\u0000\t\u202Eb "))
        val long = CustomVideoShader.cleanName("x".repeat(31) + "\uD83D\uDE00")
        assertFalse(long.any { it.isSurrogate() })
        assertEquals(31, long.length)
    }

    @Test
    fun `a taken name is numbered`() {
        assertEquals("Glow", CustomVideoShader.uniqueName("Glow", listOf("Film")))
        assertEquals("Glow 2", CustomVideoShader.uniqueName("Glow", listOf("glow")))
        assertEquals("Glow 3", CustomVideoShader.uniqueName("Glow 2", listOf("Glow", "Glow 2")))
        val long = "x".repeat(32)
        assertEquals("x".repeat(30) + " 2", CustomVideoShader.uniqueName(long, listOf(long)))
    }

    @Test
    fun `a file name has nothing a file system refuses`() {
        assertEquals("a_b_c.glsl", CustomShaderText.fileName("a/b:c"))
        assertEquals("shader.glsl", CustomShaderText.fileName(".."))
    }
}
