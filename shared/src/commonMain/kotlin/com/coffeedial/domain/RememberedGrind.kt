package com.coffeedial.domain

fun rememberedGrind(draft: ShotDraft, beans: List<Bean>, shots: List<Shot>): String? {
    val grinderId = draft.grinderId ?: return null
    val bean =
        beans.singleOrNull { it.name == draft.beanName && it.roaster == draft.roaster }
            ?: return null
    return shots.filter {
        it.bean.id == bean.id && it.grinderId == grinderId &&
            it.grind.isNotBlank()
    }
        .maxWithOrNull(compareBy<Shot> { it.createdAt }.thenBy { it.id })?.grind
}
