package com.pontoverde.app.core

/**
 * Extrai a oferta do texto reconhecido na tela.
 *
 * Os cards reais vêm em três layouts:
 *  - Uber claro:   "4 min (1.6 km)" ... "58 minutos (28.1 km)"
 *  - 99 escuro:    "6 min (1,5 km)" ... "7 min (3,3 km)"
 *  - Comfort:      "9 min • 4.4 km" ... "5 minutos • 2.0 km"
 *
 * Em todos, o **embarque vem primeiro** e o trecho depois. Por isso a extração é
 * por pares ordenados (duração + distância na mesma linha); ordenar por tamanho
 * erra em ofertas como a do Comfort, em que o embarque é maior que o trecho.
 *
 * O card real tem sempre três linhas úteis: o valor, o embarque e o
 * desembarque. Telas que não são oferta (histórico, "Oportunidades", promoção,
 * "cheguei no embarque") podem até ter um "R$" e um "km", mas não têm os dois
 * pares duração+distância — e por isso são descartadas. É a regra das três
 * linhas: sem valor em cima e sem os dois trechos, não classifica.
 *
 * A distância aceita km **e metros**: no 99 o embarque curto aparece como
 * "4 min (731 m)". O OCR também inventa "mninutos", "13.6 kmn" e "1l min";
 * esses casos são normalizados antes da leitura.
 *
 * Regra de ouro: na dúvida, não classifica. Sem valor e sem os dois trechos,
 * devolve null e o app avisa que não conseguiu ler.
 */
object ParserOferta {

    /**
     * Duração seguida de distância, na mesma linha. Aceita "min"/"minutos"
     * (inclusive "mninutos", que o OCR produz), hora ("1 h e 55 min") e
     * distância em km ou metros.
     */
    private val rePar = Regex(
        """(?:(?:(\d{1,2})\s*h(?:\s*e)?\s*(\d{1,2})?)\s*(?:m(?:n)?in(?:utos)?)?|(\d{1,3})\s*m(?:n)?in(?:utos)?)""" +
            """[^\d]{0,12}?(\d+(?:[.,]\d+)?)\s*(k\w*|m)\b""",
        RegexOption.IGNORE_CASE,
    )

    private val reValor = Regex("""R\$\s*([0-9][0-9.]*(?:,[0-9]{2})?)""")
    private val reValorSolto = Regex("""\b([0-9]{1,4},[0-9]{2})\b""")
    private val reNota = Regex("""\b([45][.,][0-9]{1,2})\b""")

    data class Lido(
        val valor: Double,
        val kmTrecho: Double,
        val minTrecho: Int,
        val kmEmbarque: Double? = null,
        val minEmbarque: Int? = null,
        val nota: Double? = null,
        val temParadas: Boolean = false,
        val passageiroNovo: Boolean = false,
    )

    /** Duração + distância de um trecho do card, na ordem em que aparecem. */
    private data class Par(val minutos: Int, val km: Double)

    /** Um par e a linha em que ele apareceu. */
    private data class ParDaLinha(val indice: Int, val par: Par)

    fun ler(texto: String?): Lido? {
        if (texto.isNullOrBlank()) return null
        val limpo = corrigirOcr(texto.replace('\u00A0', ' '))
        val linhas = limpo.lines().map { it.trim() }.filter { it.isNotEmpty() }

        // Um par por linha: é o que separa embarque e desembarque.
        val pares = linhas.mapIndexedNotNull { indice, linha ->
            extrairPares(linha).firstOrNull()?.let { ParDaLinha(indice, it) }
        }

        // Regra das três linhas: valor em cima + embarque + desembarque.
        if (pares.size < 2) return null

        val primeiroPar = pares[0].indice
        val indiceValor = linhas.subList(0, primeiroPar).indexOfFirst { temValor(it) }
        if (indiceValor < 0) return null
        val valor = extrairValor(linhas[indiceValor]) ?: return null
        if (valor <= 0) return null

        val embarque = pares[0].par
        val trecho = pares[1].par

        return Lido(
            valor = valor,
            kmTrecho = trecho.km,
            minTrecho = trecho.minutos,
            kmEmbarque = embarque.km,
            minEmbarque = embarque.minutos,
            nota = extrairNota(limpo),
            temParadas = temParadas(limpo),
            passageiroNovo = temPassageiroNovo(limpo),
        )
    }

    fun paraOferta(lido: Lido, app: AppOrigem): Oferta = Oferta(
        app = app,
        valor = lido.valor,
        kmTrecho = lido.kmTrecho,
        minTrecho = lido.minTrecho,
        kmEmbarque = lido.kmEmbarque,
        minEmbarque = lido.minEmbarque,
        nota = lido.nota,
        temParadas = lido.temParadas,
        passageiroNovo = lido.passageiroNovo,
    )

    /**
     * O OCR troca dígitos por letras com frequência: "lhe55 min" (1 h e 55),
     * "I min" (1 min), "1l min" (11 min), "19.l km" (19.1 km). Corrigir antes
     * da leitura evita perder a segunda linha do card.
     */
    private fun corrigirOcr(texto: String): String {
        var t = Regex("""(?<![0-9A-Za-zÀ-ÿ])[lI]\s*h\s*e?\s*(\d{1,2})""").replace(texto) {
            "1 h e ${it.groupValues[1]}"
        }
        // "I min" / "l min" -> "1 min"
        t = Regex(
            """(?<![0-9A-Za-zÀ-ÿ])[lI]\s*(?=m(?:n)?in(?:utos)?\b)""",
            RegexOption.IGNORE_CASE,
        ).replace(t, "1 ")
        // "1l min" / "1I min" -> "11 min"
        t = Regex(
            """(?<=\d)[lI]\s*(?=m(?:n)?in(?:utos)?\b)""",
            RegexOption.IGNORE_CASE,
        ).replace(t, "1")
        // "8,1l" / "19.l" -> "8,11" / "19.1"
        t = Regex("""([.,]\d*)[lI]\b""").replace(t) { it.groupValues[1] + "1" }
        return t
    }

    private fun extrairPares(texto: String): List<Par> =
        rePar.findAll(texto).mapNotNull { m ->
            val horas = m.groupValues[1].toIntOrNull()
            val minutosDaHora = m.groupValues[2].toIntOrNull()
            val minutos = when {
                horas != null -> horas * 60 + (minutosDaHora ?: 0)
                else -> m.groupValues[3].toIntOrNull()
            } ?: return@mapNotNull null
            var km = numero(m.groupValues[4]) ?: return@mapNotNull null
            if (m.groupValues[5].equals("m", ignoreCase = true)) km /= 1000.0
            if (km <= 0 || km > 2000 || minutos <= 0 || minutos > 24 * 60) return@mapNotNull null
            Par(minutos, km)
        }.toList()

    /** A linha tem um valor em reais que não é "Est. de R$/km" nem preço por km. */
    private fun temValor(linha: String): Boolean {
        for (m in reValor.findAll(linha)) {
            val antes = linha.substring((m.range.first - 12).coerceAtLeast(0), m.range.first)
            if (antes.contains("Est.", ignoreCase = true)) continue
            if (seguidoDePorKm(linha, m.range.last)) continue
            return true
        }
        return false
    }

    private fun extrairValor(texto: String): Double? {
        for (m in reValor.findAll(texto)) {
            val antes = texto.substring((m.range.first - 12).coerceAtLeast(0), m.range.first)
            if (antes.contains("Est.", ignoreCase = true)) continue
            if (seguidoDePorKm(texto, m.range.last)) continue
            return numero(m.groupValues[1])
        }
        // O número solto também não pode ser o preço por km: em "R$ 1,54/km"
        // o valor da corrida é outro, e pegar o 1,54 registrava corrida de R$ 1,54.
        return reValorSolto.findAll(texto)
            .firstOrNull { !seguidoDePorKm(texto, it.range.last) }
            ?.let { numero(it.groupValues[1]) }
    }

    /** Verdadeiro quando o número é seguido de "/km" ou "por km" no texto. */
    private fun seguidoDePorKm(texto: String, fim: Int): Boolean {
        val depois = texto.substring(fim + 1, (fim + 9).coerceAtMost(texto.length))
            .trimStart()
            .lowercase()
        return depois.startsWith("/km") || depois.startsWith("/ km") ||
            depois.startsWith("por km") || depois.startsWith("porkm")
    }

    private fun extrairNota(texto: String): Double? {
        reNota.findAll(texto).forEach { m ->
            val antes = texto.substring((m.range.first - 3).coerceAtLeast(0), m.range.first)
            val depois = texto.substring(m.range.last + 1, (m.range.last + 8).coerceAtMost(texto.length))
                .trimStart()
            if (antes.contains("R$")) return@forEach
            // "4.4 km" e "4 min" são distância e duração, não nota
            if (Regex("""^(km|min)\b""", RegexOption.IGNORE_CASE).containsMatchIn(depois)) return@forEach
            numero(m.groupValues[1])?.let { if (it in 1.0..5.0) return it }
        }
        return null
    }

    private fun temParadas(texto: String): Boolean {
        val tem = Regex("""\bparadas?\b""", RegexOption.IGNORE_CASE).containsMatchIn(texto) ||
            Regex("""parada\(s\)""", RegexOption.IGNORE_CASE).containsMatchIn(texto)
        val sem = Regex("""sem\s+paradas?""", RegexOption.IGNORE_CASE).containsMatchIn(texto)
        return tem && !sem
    }

    private fun temPassageiroNovo(texto: String): Boolean =
        Regex("""passageiro\s+novo|novo\s+passageiro""", RegexOption.IGNORE_CASE).containsMatchIn(texto)

    /** Converte "1.234,56", "1234,56" e "12.5" para Double. */
    fun numero(bruto: String?): Double? {
        if (bruto.isNullOrBlank()) return null
        val limpo = bruto.replace(" ", "")
        val normalizado = if (limpo.contains(',')) {
            limpo.replace(".", "").replace(',', '.')
        } else {
            limpo
        }
        return normalizado.toDoubleOrNull()
    }
}
