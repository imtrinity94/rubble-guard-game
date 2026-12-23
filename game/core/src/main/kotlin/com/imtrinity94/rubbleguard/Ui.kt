package com.imtrinity94.rubbleguard

import com.badlogic.gdx.graphics.Color
import com.badlogic.gdx.graphics.g2d.Batch
import com.badlogic.gdx.math.Interpolation
import com.badlogic.gdx.scenes.scene2d.Actor
import com.badlogic.gdx.scenes.scene2d.InputEvent
import com.badlogic.gdx.scenes.scene2d.Touchable
import com.badlogic.gdx.scenes.scene2d.actions.Actions
import com.badlogic.gdx.scenes.scene2d.ui.Image
import com.badlogic.gdx.scenes.scene2d.ui.Label
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane
import com.badlogic.gdx.scenes.scene2d.ui.Table
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener
import com.badlogic.gdx.scenes.scene2d.utils.Drawable
import com.badlogic.gdx.utils.Align
import com.badlogic.gdx.utils.Scaling

/** A pressable steel plate. [look] is btn, main or on. */
class Plate(private val ui: Ui, look: String, val act: () -> Unit) : Table() {
    private var up: Drawable = ui.back(look); private val down: Drawable = ui.back(if (look == "main") "main_down" else "btn_down")
    var off = false; set(v) { field = v; touchable = if (v) Touchable.disabled else Touchable.enabled; color.a = if (v) .42f else 1f }
    private val click = object : ClickListener() { override fun clicked(e: InputEvent?, x: Float, y: Float) { ui.click(); act() } }
    init { background = up; touchable = Touchable.enabled; pad(6f, 14f, 10f, 14f); addListener(click); isTransform = false }
    fun look(name: String) { up = ui.back(name); background = up }
    /** Moved by a controller or keys. */
    var chosen = false
    override fun draw(batch: Batch, alpha: Float) {
        background = if (click.isVisualPressed) down else up; val shift = if (click.isVisualPressed) -3f else 0f; y += shift; super.draw(batch, alpha); y -= shift
        if (chosen) { batch.setColor(GOLD.r, GOLD.g, GOLD.b, alpha); val w = ui.art["white"]; batch.draw(w, x - 3, y - 3, width + 6, 3f); batch.draw(w, x - 3, y + height, width + 6, 3f); batch.draw(w, x - 3, y, 3f, height); batch.draw(w, x + width, y, 3f, height); batch.color = Color.WHITE }
    }
}

/** Small builders so every screen is made of the same parts. */
class Ui(val art: Art, val click: () -> Unit) {
    private val backs = HashMap<String, Drawable>()
    fun back(name: String): Drawable = backs.getOrPut(name) { art.patch("ui_$name", 12f) }
    fun text(s: String, size: Int = 17, color: Color = INK, face: String = "medium", wrap: Boolean = false, align: Int = Align.left, shadow: Boolean = false) =
        Label(s, Label.LabelStyle(art.font(face, size, shadow), color)).apply { this.wrap = wrap; setAlignment(align); touchable = Touchable.disabled }
    fun title(s: String, size: Int = 34, color: Color = INK) = text(s, size, color, "stencil", shadow = true)
    fun image(name: String, tint: Color = Color.WHITE) = Image(art.pic(name), Scaling.fit).apply { color = tint; touchable = Touchable.disabled }
    fun button(s: String, look: String = "btn", size: Int = 18, icon: String? = null, act: () -> Unit) = Plate(this, look, act).apply {
        icon?.let { add(image(it)).size(size * 1.3f).padRight(8f) }; add(text(s, size, if (look == "on") NIGHT else INK, if (look == "main") "stencil" else "bold")).padTop(2f) }
    fun iconButton(icon: String, size: Float = 48f, act: () -> Unit) = Plate(this, "btn", act).apply { pad(4f, 4f, 8f, 4f); add(image(icon)).size(size * .5f) }
    fun panel(name: String = "panel") = Table().apply { background = back(name); pad(16f) }
    fun scroll(t: Table) = ScrollPane(t).apply { setScrollingDisabled(true, false); setOverscroll(false, true); setFadeScrollBars(true) }

    /** Slides and fades in, each a little after the one before. */
    fun enter(vararg a: Actor, from: Float = -26f, wait: Float = 0f) = a.forEachIndexed { i, x -> x.color.a.let { full -> x.color.a = 0f; x.addAction(Actions.sequence(Actions.delay(wait + i * .05f), Actions.moveBy(0f, from), Actions.parallel(Actions.alpha(full, .22f), Actions.moveBy(0f, -from, .3f, Interpolation.pow3Out)))) } }
}
