package com.pontoverde.app.core

import kotlin.math.abs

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
 * Exceção: quando o motorista já está no ponto, o embarque aparece como
 * "1 min 0 km". O par de 0 km vale como embarque **só** com convite para
 * aceitar ou tarifa por km no texto; sozinho ele é navegação ("chegue ao
 * destino") e a tela não classifica.
 *
 * A distância aceita km **e metros**: no 99 o embarque curto aparece como
 * "4 min (731 m)". O OCR também inventa "mninutos", "13.6 kmn" e "1l min";
 * esses casos são normalizados antes da leitura.
 *
 * O valor é conferido contra a tarifa por km que o app mostra ("Est. de
 * R$1,88/km" no Uber, "R$2,74/km" no 99): valor ≈ tarifa × km total. Isso
 * resolve o cabeçalho de ganhos do dia (R$ 151,26) e as linhas de tarifa
 * (R$1,00 Tarifa base, R$2,76 por embarque), que já foram lidas como oferta.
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

    /** Valor sem o "R$" legível: "RS17,90", "P$ 8,24", "99$ 12,40". */
    private val reValorCifrao = Regex("""[${'$'}S]\s*([0-9]{1,4}(?:\.[0-9]{3})*,[0-9]{2})""")

    /** Tarifa por km: "Est. de R$1,88/km" (Uber) ou "R$2,74/km" (99). */
    private val reTarifa = Regex(
        """(?:Est\.?\s*de\s*)?R\$\s*([0-9]+(?:[.,][0-9]+)?)\s*/\s*km""",
        RegexOption.IGNORE_CASE,
    )

    private val reNota = Regex("""\b([45][.,][0-9]{1,2})\b""")

    /** Linha que parece valor mas é tarifa, bônus ou acréscimo. */
    private val reNaoValor = Regex(
        """^\s*(?:reais\s+)?por\b|tarifa base|din[aâ]mica|taxa|inclu|a mais""",
        RegexOption.IGNORE_CASE,
    )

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

    /** Um valor em reais candidato e o texto cru de onde ele saiu. */
    private data class Candidato(val valor: Double, val bruto: String)

    fun ler(texto: String?): Lido? {
        if (texto.isNullOrBlank()) return null
        val limpo = corrigirOcr(texto.replace('\u00A0', ' '))
        val linhas = limpo.lines().map { it.trim() }.filter { it.isNotEmpty() }

        // Um par por linha: é o que separa embarque e desembarque.
        val pares = linhas.mapIndexedNotNull { indice, linha ->
            extrairPares(linha).firstOrNull()?.let { ParDaLinha(indice, it) }
        }
        if (pares.isEmpty()) return null

        // Embarque de 0 km é real ("motorista já no ponto"), mas só dentro de
        // um cartão de oferta. Sem convite nem tarifa, o par zerado é
        // navegação e não pode virar o embarque de uma corrida.
        if (pares[0].par.km <= 0 && !temConviteOuTarifa(limpo)) return null

        // Regra das três linhas: valor em cima + embarque + desembarque.
        if (pares.size < 2) return null

        val embarque = pares[0].par
        val trecho = pares[1].par

        // "16 minutos • 5.4 m": o OCR trocou km por m e o trecho virou 5 m.
        // Um desembarque abaixo de 100 m não existe; quando aparece, é leitura
        // errada (o par falso "1.7 m" do histórico) e a oferta não classifica.
        if (trecho.km < 0.1) return null

        val valor = escolherValor(
            linhas = linhas,
            ate = pares[0].indice,
            tarifa = extrairTarifa(limpo),
            kmTotal = embarque.km + trecho.km,
        ) ?: return null
        if (valor <= 0) return null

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

    /**
     * Há ao menos um par duração+distância no texto?
     *
     * Tela de mapa, histórico e "Oportunidades" não têm par nenhum. Oferta com
     * uma linha só (o OCR perdeu a outra) continua passando.
     */
    fun temPar(texto: String?): Boolean {
        if (texto.isNullOrBlank()) return false
        val limpo = corrigirOcr(texto.replace('\u00A0', ' '))
        // Par de 0 km não basta: é o que a navegação mostra ao chegar.
        return limpo.lines().any { linha -> extrairPares(linha).any { it.km > 0 } }
    }

    /** Convite para aceitar ou tarifa por km: sinais de cartão de oferta. */
    private fun temConviteOuTarifa(texto: String): Boolean {
        val convite = Regex(
            """\b(?:aceitar|recusar|tenho\s+interesse)\b""",
            RegexOption.IGNORE_CASE,
        ).containsMatchIn(texto)
        return convite || extrairTarifa(texto) != null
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
     * "I min" (1 min), "1l min" (11 min), "19.l km" (19.1 km), "minl8 km"
     * (1,8 km), "minutosl1.0 km" (11.0 km). Corrigir antes da leitura evita
     * perder a segunda linha do card.
     */
    private fun corrigirOcr(texto: String): String {
        var t = Regex("""(?<![0-9A-Za-zÀ-ÿ])[lI|L]\s*h\s*e?\s*(\d{1,2})""").replace(texto) {
            "1 h e ${it.groupValues[1]}"
        }
        // "|min" -> "11 min": dois "1" finos fundidos em uma barra.
        // O lookahead aceita dígito logo depois de "minutos" porque o OCR
        // gruda a distância: "1l minutos3.4 km" (sem espaço).
        t = Regex(
            """(?<![0-9A-Za-zÀ-ÿ])\|\s*(?=m(?:n)?in(?:utos)?(?:\b|\d))""",
            RegexOption.IGNORE_CASE,
        ).replace(t, "11 ")
        // "I min" / "l min" / "L min" -> "1 min"
        t = Regex(
            """(?<![0-9A-Za-zÀ-ÿ])[lI|L]\s*(?=m(?:n)?in(?:utos)?(?:\b|\d))""",
            RegexOption.IGNORE_CASE,
        ).replace(t, "1 ")
        // "1l min" / "1I min" -> "11 min"
        t = Regex(
            """(?<=\d)[lI|L]\s*(?=m(?:n)?in(?:utos)?(?:\b|\d))""",
            RegexOption.IGNORE_CASE,
        ).replace(t, "1")
        // "minl8 km" -> "min18 km"; "minl.3 km" -> "min1.3 km"
        t = Regex("""(?<=min)[lI|L](?=[.,]?\d)""", RegexOption.IGNORE_CASE).replace(t, "1")
        t = Regex("""(?<=minutos)[lI|L](?=[.,]?\d)""", RegexOption.IGNORE_CASE).replace(t, "1")
        // "3l km" -> "31 km"
        t = Regex("""(?<=\d)[lI|L](?=\d)""").replace(t, "1")
        // "l8 km" / "l.0 km" -> "18 km" / "1.0 km"
        t = Regex("""(?<![0-9A-Za-zÀ-ÿ])[lI|L](?=[.,]?\d)""").replace(t, "1")
        // "8,1l" / "19.l" -> "8,11" / "19.1"
        t = Regex("""([.,]\d*)[lI|L]\b""").replace(t) { it.groupValues[1] + "1" }
        // Separador duplicado: "6.,4 km" -> "6.4 km".
        t = Regex("""(\d)([.,])[.,]+(\d)""").replace(t) { m ->
            m.groupValues[1] + m.groupValues[2] + m.groupValues[3]
        }
        return t
    }

    private fun extrairPares(texto: String): List<Par> =
        rePar.findAll(texto).mapNotNull { m ->
            val horas = m.groupValues[1].toIntOrNull()
            val minutosDaHora = m.groupValues[2].toIntOrNull()
            var minutos = when {
                horas != null -> horas * 60 + (minutosDaHora ?: 0)
                else -> m.groupValues[3].toIntOrNull()
            } ?: return@mapNotNull null

            val bruto = m.groupValues[4]
            var km = numero(bruto) ?: return@mapNotNull null
            val unidade = m.groupValues[5].lowercase()

            if (unidade == "m") {
                val metros = km
                km /= 1000.0
                // "16 minutos • 5.4 m" é 5,4 km: em metros a velocidade daria
                // 20 m/h. Só vale para trecho, porque embarque curto em metros
                // é comum ("3 min (558 m)").
                if (km < 0.1 && minutos >= 2) {
                    val velocidade = metros / (minutos / 60.0)
                    if (velocidade in 3.0..120.0) km = metros
                }
            } else {
                // "86min1.5 km" é 6 min: o OCR grudou um dígito na frente.
                if (km <= 5 && minutos >= 60 && km / (minutos / 60.0) < 3) {
                    val alternativo = minutos.toString().drop(1).toIntOrNull()
                    if (alternativo != null && alternativo in 2..60) minutos = alternativo
                }
                val velocidade = km / (minutos / 60.0)
                // Decimal perdido pelo OCR: "72 km" em 19 min são 7,2 km.
                if (velocidade > 200 || (velocidade >= 120 && !bruto.contains(',') && !bruto.contains('.'))) {
                    if (km / 10.0 >= 0.1) km /= 10.0
                }
            }

            // 0 km é aceito aqui porque o embarque pode ser "motorista já no
            // ponto"; quem decide se o par zerado vale é o `ler`.
            if (km > 2000 || minutos <= 0 || minutos > 24 * 60) return@mapNotNull null
            // Carro não faz 200 km/h de média: par impossível é leitura errada.
            if (km / (minutos / 60.0) > 200) return@mapNotNull null
            Par(minutos, km)
        }.toList()

    /** Tarifa por km, com a vírgula que o OCR às vezes perde ("R$165/km"). */
    private fun extrairTarifa(texto: String): Double? {
        var tarifa = numero(reTarifa.find(texto)?.groupValues?.get(1)) ?: return null
        while (tarifa > 20) tarifa /= 10
        return tarifa
    }

    /**
     * Valores candidatos acima do primeiro par, do topo para o card.
     *
     * Ficam de fora o "Est. de R$/km", o "R$X por km", o "+R$X incluído" e as
     * linhas de tarifa/bônus ("R$1,00 Tarifa base dinâmica", "R$2,76 por
     * embarque", "R$2,00 a mais por corrida").
     */
    private fun candidatos(linhas: List<String>, ate: Int): List<Candidato> {
        val out = mutableListOf<Candidato>()
        for (i in 0 until ate) {
            val linha = linhas[i]
            for (m in reValor.findAll(linha)) {
                candidato(linha, m.range.first, m.range.last, m.groupValues[1])?.let { out += it }
            }
            for (m in reValorCifrao.findAll(linha)) {
                candidato(linha, m.range.first, m.range.last, m.groupValues[1])?.let { out += it }
            }
        }
        return out
    }

    private fun candidato(linha: String, inicio: Int, fim: Int, bruto: String): Candidato? {
        val antes = linha.substring((inicio - 14).coerceAtLeast(0), inicio)
        if (antes.contains("Est.", ignoreCase = true)) return null
        if (seguidoDePorKm(linha, fim)) return null
        val depois = linha.substring(fim + 1, (fim + 41).coerceAtMost(linha.length))
        if (antes.contains('+') || reNaoValor.containsMatchIn(depois)) return null
        val valor = numero(bruto) ?: return null
        return if (valor > 0) Candidato(valor, bruto) else null
    }

    /**
     * Escolhe o valor da oferta.
     *
     * Com a tarifa por km, o alvo é `tarifa × km total` — é o que separa o
     * valor do card do ganho do dia no topo da tela e das linhas de tarifa.
     * Sem tarifa, fica o candidato mais próximo do card (o último acima do
     * primeiro par), que nos 99 é o próprio valor.
     */
    private fun escolherValor(linhas: List<String>, ate: Int, tarifa: Double?, kmTotal: Double): Double? {
        val candidatos = candidatos(linhas, ate)
        if (candidatos.isEmpty()) return null

        if (tarifa != null && tarifa in 0.5..10.0 && kmTotal > 0) {
            val alvo = tarifa * kmTotal
            val ordenados = candidatos.sortedBy { abs(it.valor - alvo) }
            var valor = ordenados[0].valor
            // "R$ 705" sem a vírgula: 7,05. Só tenta escalas quando o número
            // cru não tem separador — "R$ 49,36" é 49,36 e não 4,936.
            if (!ordenados[0].bruto.contains(',') && !ordenados[0].bruto.contains('.')) {
                for (fator in doubleArrayOf(100.0, 10.0, 0.1, 0.01)) {
                    if (abs(valor * fator - alvo) / alvo < 0.25) {
                        valor *= fator
                        break
                    }
                }
            }
            if (abs(valor - alvo) / alvo <= 0.5) return valor
        }

        val escolhido = candidatos.last()
        // "R$707o" = R$ 7,07: a vírgula sumiu e nenhuma oferta real passa de
        // R$ 300. Só vale para número cru sem separador ("R$ 1.234,56" fica).
        val valor = escolhido.valor
        val semSeparador = !escolhido.bruto.contains(',') && !escolhido.bruto.contains('.')
        return if (valor >= 300 && semSeparador) valor / 100 else valor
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
