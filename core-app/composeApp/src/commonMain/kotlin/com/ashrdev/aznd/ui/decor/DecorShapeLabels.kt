package com.ashrdev.aznd.ui.decor

/** The display name of built-in shape [id] (null if unknown). */
fun decorShapeLabel(id: String): String? = DecorShapes.byId(id)?.label
