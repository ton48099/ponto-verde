package com.pontoverde.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ParserTest {

    @Test
    fun `le oferta completa`() {
        val lido = ParserOferta.ler(
            "R$ 37,03\nEst. de R$1,25/km\n4,88 (1039)\n4 min (1.6 km)\n58 minutos (28.1 km)",
        )
        assertNotNull(lido)
        assertEquals(37.03, lido!!.valor, 0.001)
        assertEquals(28.1, lido.kmTrecho, 0.001)
        assertEquals(58, lido.minTrecho)
        assertEquals(1.6, lido.kmEmbarque!!, 0.001)
    }

    @Test
    fun `corrige hora lida como lhe`() {
        // texto real do OCR do card de R$ 204,93: "1 h e 55 min" virou "lhe55 min"
        val lido = ParserOferta.ler("R$ 204,93\n3 min (0.8 km)\nlhe55 min (109.9 km)")
        assertEquals(115, lido!!.minTrecho)
        assertEquals(3, lido.minEmbarque)
        assertEquals(118, lido.minTrecho + lido.minEmbarque!!)
    }

    @Test
    fun `embarque vem primeiro e trecho depois`() {
        val lido = ParserOferta.ler("R$ 10,20\n9 min (2,5 km)\n15 min (5,5 km)\n4,88")
        assertEquals(5.5, lido!!.kmTrecho, 0.001)
        assertEquals(2.5, lido.kmEmbarque!!, 0.001)
    }

    @Test
    fun `sem valor nao classifica`() {
        assertNull(ParserOferta.ler("28,1 km\n58 min"))
        assertNull(ParserOferta.ler("6 min (1 km)\n20 min (10 km)"))
    }

    @Test
    fun `sem distancia nao classifica`() {
        assertNull(ParserOferta.ler("R$ 37,03\n58 min"))
    }

    @Test
    fun `converte hora e minuto`() {
        val lido = ParserOferta.ler("R$ 118,89\n3 min (0.8 km)\n1 h e 19 min (71,7 km)")
        assertEquals(79, lido!!.minTrecho)
        assertEquals(71.7, lido.kmTrecho, 0.001)
    }

    @Test
    fun `aceita ponto de milhar`() {
        val lido = ParserOferta.ler("R$ 1.234,56\n10 min (2 km)\n10 h (500 km)")
        assertEquals(1234.56, lido!!.valor, 0.001)
        assertEquals(500.0, lido.kmTrecho, 0.001)
        assertEquals(600, lido.minTrecho)
    }

    @Test
    fun `nao confunde dinheiro com nota`() {
        val lido = ParserOferta.ler("R$ 4,88\n5 min (1 km)\n20 min (10 km)")
        assertNull(lido!!.nota)
    }

    @Test
    fun `detecta paradas e passageiro novo`() {
        val lido = ParserOferta.ler(
            "R$ 37,03\n4 min (1.6 km)\n2 paradas\n58 minutos (28.1 km)\nPassageiro novo",
        )
        assertEquals(true, lido!!.temParadas)
        assertEquals(true, lido.passageiroNovo)
    }

    @Test
    fun `nao usa o preco por km como valor da corrida`() {
        // Card do 99 mostra "R$ 1,54/km": antes isso virava uma corrida de R$ 1,54
        // no histórico. Sem outro valor no texto, é melhor não classificar.
        assertNull(ParserOferta.ler("R\$ 1,54/km\n6 min (2 km)\n14 min (14 km)"))
        assertNull(ParserOferta.ler("13x R\$ 1,54 por km\n6 min (2 km)\n14 min (14 km)"))
    }

    @Test
    fun `exige embarque e desembarque`() {
        // Sem a segunda linha de trecho não dá para saber qual é o embarque.
        assertNull(ParserOferta.ler("R$ 20,00\n8 min (3 km)"))
        assertNull(ParserOferta.ler("R$ 20,00\n8 min (3 km)\nAceitar"))
    }

    @Test
    fun `descarta tela de oportunidades`() {
        // Tela real do Uber: promoções com "R$", km e janelas de minutos, mas
        // nenhum par duração+distância na mesma linha.
        val texto = """
            Uber Driver
            Você está online
            Oportunidades
            Oportunidade
            R$ 24,24, 9.0 km Uber Pet
            1-12 min
            +R$ 15
            +R$ 10,75
            Página inicial
        """.trimIndent()
        assertNull(ParserOferta.ler(texto))
    }

    @Test
    fun `descarta historico de reservas`() {
        // Tela real de reservas: valor e km juntos, mas a duração é o horário.
        val texto = """
            Descubra
            Lembretes
            4:40
            R$ 18,35, 5.5 km Uber X
            R. XY, 5 - Guajuviras, Canoas
            Reservas
            Aceitar
        """.trimIndent()
        assertNull(ParserOferta.ler(texto))
    }

    @Test
    fun `valor precisa ficar acima do embarque`() {
        assertNull(ParserOferta.ler("6 min (2 km)\n14 min (14 km)\nR$ 20,00"))
    }

    @Test
    fun `embarque em metros vira km`() {
        val lido = ParserOferta.ler("R$ 58,60\n4min (812m)\n57min (46,7km)")
        assertEquals(0.812, lido!!.kmEmbarque!!, 0.0001)
        assertEquals(46.7, lido.kmTrecho, 0.001)
        assertEquals(57, lido.minTrecho)
    }

    @Test
    fun `normaliza mninutos`() {
        val lido = ParserOferta.ler(
            "R$ 22,15\n9 min • 5.2 km\n5,00 (51)\nl parada\n30 mninutos• 15.0 km",
        )
        assertEquals(9, lido!!.minEmbarque)
        assertEquals(30, lido.minTrecho)
        assertEquals(15.0, lido.kmTrecho, 0.001)
    }

    @Test
    fun `normaliza 1l min`() {
        val lido = ParserOferta.ler("R$ 12,89\n1l min • 6.5 km\n1l minutos • 5.7 km")
        assertEquals(11, lido!!.minEmbarque)
        assertEquals(11, lido.minTrecho)
        assertEquals(5.7, lido.kmTrecho, 0.001)
    }

    @Test
    fun `ignora texto vazio`() {
        assertNull(ParserOferta.ler(""))
        assertNull(ParserOferta.ler(null))
    }
}
