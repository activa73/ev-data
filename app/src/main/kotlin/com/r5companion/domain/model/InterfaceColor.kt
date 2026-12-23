package com.r5companion.domain.model

/** Coloris officiels de la Renault 5 E-Tech electric, utilisés comme teinte d'accent de l'interface. */
enum class InterfaceColor(val label: String) {
    JAUNE_POP("Jaune Pop"),
    VERT_POP("Vert Pop"),
    BLEU_NOCTURNE("Bleu Nocturne"),
    BLANC_NACRE("Blanc Nacré"),
    NOIR_ETOILE("Noir Étoilé"),
    ROUGE_FLAMME("Rouge Flamme"),
    GRIS_SCHISTE("Gris Schiste"),
    ;

    companion object {
        val DEFAULT = BLEU_NOCTURNE
    }
}
