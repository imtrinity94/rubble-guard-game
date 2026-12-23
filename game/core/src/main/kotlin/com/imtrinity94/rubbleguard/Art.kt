package com.imtrinity94.rubbleguard

import com.badlogic.gdx.Gdx
import com.badlogic.gdx.assets.AssetManager
import com.badlogic.gdx.audio.Music
import com.badlogic.gdx.audio.Sound
import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.Texture
import com.badlogic.gdx.graphics.Texture.TextureFilter
import com.badlogic.gdx.graphics.Texture.TextureWrap
import com.badlogic.gdx.graphics.g2d.Batch
import com.badlogic.gdx.graphics.g2d.BitmapFont
import com.badlogic.gdx.graphics.g2d.TextureAtlas
import com.badlogic.gdx.graphics.g2d.TextureAtlas.AtlasRegion
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator
import com.badlogic.gdx.assets.loaders.TextureLoader.TextureParameter
import com.badlogic.gdx.scenes.scene2d.utils.NinePatchDrawable
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable

val INK: Color = Color.valueOf("f3ece4"); val DIM: Color = Color.valueOf("b8aca0"); val BRICK_RED: Color = Color.valueOf("d9532c"); val GOLD: Color = Color.valueOf("f2c24e"); val NIGHT: Color = Color.valueOf("14110f")

/** Loads and hands out pictures, sounds and letters. [dp] is how many pixels one interface unit takes. */
class Art(val dp: Float) {
    private val files = AssetManager()
    private val grounds = listOf("ground_yard", "ground_asphalt", "ground_dust", "ground_steelyard"); private val walls = listOf("w_brick", "w_steel", "w_stone", "w_titan", "w_plat")
    private val noises = listOf("shot", "shotfoe", "shotbig", "brick", "steel", "boom", "big", "fall", "alarm", "get", "win", "jet", "wind", "click", "lose", "clang", "count", "go")
    lateinit var atlas: TextureAtlas; private set
    private val found = HashMap<String, AtlasRegion>()
    private val fonts = HashMap<String, BitmapFont>()

    init {
        val tiled = TextureParameter().apply { genMipMaps = true; minFilter = TextureFilter.MipMapLinearLinear; magFilter = TextureFilter.Linear; wrapU = TextureWrap.Repeat; wrapV = TextureWrap.Repeat }
        files.load("game.atlas", TextureAtlas::class.java)
        for (g in grounds + walls + listOf("plate_dark", "ripples")) files.load("$g.jpg", Texture::class.java, tiled)
        for (s in noises) files.load("sound/$s.ogg", Sound::class.java); files.load("sound/engine.wav", Sound::class.java)
        for (m in listOf("yard", "banner")) files.load("music/$m.ogg", Music::class.java)
    }
    val progress get() = files.progress
    fun load(): Boolean { if (!files.update(12)) return false; if (!::atlas.isInitialized) atlas = files.get("game.atlas", TextureAtlas::class.java); return true }

    fun tex(name: String): Texture = files.get("$name.jpg", Texture::class.java)
    fun has(name: String) = found.containsKey(name) || atlas.findRegion(name) != null
    operator fun get(name: String): AtlasRegion = found.getOrPut(name) { (atlas.findRegion(name) ?: error("No picture called $name")).apply { if (name == "white") setRegion(regionX + 12, regionY + 12, 8, 8) } }
    fun sound(name: String): Sound = files.get(if (name == "engine") "sound/engine.wav" else "sound/$name.ogg", Sound::class.java)
    fun music(name: String): Music = files.get("music/$name.ogg", Music::class.java)

    /** Letters of the given height in interface units, drawn at the screen's own sharpness. */
    fun font(face: String, size: Int, shadow: Boolean = false): BitmapFont = fonts.getOrPut("$face$size$shadow") {
        val gen = FreeTypeFontGenerator(Gdx.files.internal("fonts/$face.ttf"))
        val f = gen.generateFont(FreeTypeFontGenerator.FreeTypeFontParameter().apply {
            this.size = (size * dp).toInt().coerceAtLeast(6); minFilter = TextureFilter.Linear; magFilter = TextureFilter.Linear; characters = FreeTypeFontGenerator.DEFAULT_CHARS + "·×–’“”"
            if (shadow) { borderWidth = (size * dp * .07f).coerceAtLeast(1f); borderColor = Color(.06f, .05f, .04f, .92f); shadowOffsetY = (size * dp * .05f).toInt().coerceAtLeast(1); shadowColor = Color(0f, 0f, 0f, .55f) }
        })
        gen.dispose(); f.setUseIntegerPositions(false); f.data.setScale(1 / dp); f
    }
    fun patch(name: String, pad: Float = 0f) = NinePatchDrawable(atlas.createPatch(name)).apply { patch.scale(.5f, .5f); if (pad > 0) { leftWidth = pad; rightWidth = pad; topHeight = pad; bottomHeight = pad }; minWidth = 0f; minHeight = 0f }
    fun pic(name: String) = TextureRegionDrawable(this[name])
    fun dispose() { files.dispose(); fonts.values.forEach { it.dispose() } }
}

/** Draws a picture centred on x, y with its untrimmed width, turned [turn] degrees anticlockwise. */
fun Batch.pic(r: AtlasRegion, x: Float, y: Float, width: Float, turn: Float = 0f, height: Float = width * r.originalHeight / r.originalWidth) {
    val kx = width / r.originalWidth; val ky = height / r.originalHeight; val left = r.offsetX * kx - width / 2; val low = r.offsetY * ky - height / 2
    draw(r, x + left, y + low, -left, -low, r.packedWidth * kx, r.packedHeight * ky, 1f, 1f, turn)
}
