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

    @Test
    fun `tarifa base do 99 nao e o valor`() {
        // Card real: o valor é R$ 17,90; "R$1,00 Tarifa base dinâmica" está
        // logo acima dos trechos e antes virava uma corrida de R$ 1,00.
        val lido = ParserOferta.ler(
            "Pgto. no app\nRS17,90 +2x\nR$2,74/km\n4,95 999 corridas\n" +
                "R$1,00 Tarifa base dinâmica incl.\n3 min (558 m)\n18 min (6 km)",
        )!!
        assertEquals(17.90, lido.valor, 0.001)
        assertEquals(0.558, lido.kmEmbarque!!, 0.001)
        assertEquals(6.0, lido.kmTrecho, 0.001)
    }

    @Test
    fun `ganho do dia no topo nao e o valor`() {
        // O R$ 25,83 no topo é o ganho do dia; a oferta é o R$ 20,07.
        val lido = ParserOferta.ler(
            "R\$25,83\n2 Priority Exclusivo\nR\$ 20,07\nEst. de R\$1,88/km\n" +
                "2 min • 0,4 km\n+R\$ 3,13 incluída para retirada\n28 minutos • 10.3 km",
        )!!
        assertEquals(20.07, lido.valor, 0.001)
        assertEquals(10.3, lido.kmTrecho, 0.001)
        assertEquals(0.4, lido.kmEmbarque!!, 0.001)
    }

    @Test
    fun `decimal perdido depois de min`() {
        // "4 min•l8 km" é 4 min e 1,8 km (18 km em 4 min seria 270 km/h).
        val lido = ParserOferta.ler(
            "R\$ 14,96\nEst. de R\$2,54/km\n4 min•l8 km\n12 minutos 4.1 km",
        )!!
        assertEquals(14.96, lido.valor, 0.001)
        assertEquals(1.8, lido.kmEmbarque!!, 0.001)
        assertEquals(4.1, lido.kmTrecho, 0.001)
    }

    @Test
    fun `minutos colado no decimal`() {
        // "23 minutosl1.0 km" é 23 min e 11,0 km, não 1,0 km.
        val lido = ParserOferta.ler(
            "R\$ 15,69\nEst. de R\$1,38/km\n2 min 0.4 km\n23 minutosl1.0 km",
        )!!
        assertEquals(15.69, lido.valor, 0.001)
        assertEquals(11.0, lido.kmTrecho, 0.001)
    }

    @Test
    fun `desembarque em metros que na verdade e km`() {
        // "16 minutos • 5.4 m" é 5,4 km: em metros daria 20 m/h.
        val lido = ParserOferta.ler(
            "R\$ 10,59\nEst. de R\$1,49/km\n6min1.7km\n16 minutos• 5.4 m",
        )!!
        assertEquals(10.59, lido.valor, 0.001)
        assertEquals(5.4, lido.kmTrecho, 0.001)
    }

    @Test
    fun `desembarque curto demais nao classifica`() {
        // 40 m em 5 min não é oferta: é par falso de tela que não é card.
        assertNull(ParserOferta.ler("R\$ 20,00\n3 min (1.5 km)\n5 min (40 m)"))
    }

    @Test
    fun `minuto com digito grudado na frente`() {
        // "86min•1.5 km" é 6 min (86 min para 1,5 km daria 1 km/h).
        val lido = ParserOferta.ler(
            "R\$ 9,44\nEst. de R\$1,66/km\n86min•1.5 km\n13 minutos 4.2 km",
        )!!
        assertEquals(6, lido.minEmbarque)
        assertEquals(9.44, lido.valor, 0.001)
    }

    @Test
    fun `valor com virgula perdida`() {
        // "R$707o" = R$ 7,07.
        val lido = ParserOferta.ler("R\$707o\n3min 0.7 km\n7 minutos 2.2 km")!!
        assertEquals(7.07, lido.valor, 0.001)
    }

    @Test
    fun `tarifa com virgula perdida`() {
        // "Est. de R$L,31/km" é 1,31 (o L é o 1).
        val lido = ParserOferta.ler(
            "R\$ 19,45\nEst. de R\$L,31/km\n3 min 1.2 km\n29 minutos 13.7 km",
        )!!
        assertEquals(19.45, lido.valor, 0.001)
    }

    @Test
    fun `bonus por corrida nao e o valor`() {
        val lido = ParserOferta.ler(
            "R\$7,30\nS R\$2,00 a mais por corrida\n4,97 364 corridas\n" +
                "7 min (1,4 km)\n10 min (4 km)",
        )!!
        assertEquals(7.30, lido.valor, 0.001)
    }

    @Test
    fun `tem par separa oferta de tela sem trecho`() {
        // Portão do corretor de IA: "Oportunidades" tem R$ e km, mas nenhum par.
        assertNull(ParserOferta.ler("Oportunidades\nR\$ 24,24, 9.0 km Uber Pet\n1-12 min"))
        assertEquals(false, ParserOferta.temPar("Oportunidades\nR\$ 24,24, 9.0 km Uber Pet\n1-12 min"))
        assertEquals(true, ParserOferta.temPar("R\$ 20,00\n8 min (3 km)"))
    }

    @Test
    fun `onze minutos grudado no km sem separador`() {
        // OCR real: "1l minutos3.4 km" (11 min, 3,4 km), sem espaço antes do km.
        val lido = ParserOferta.ler(
            "R\$ 7,03\nEst. de R\$1,85/km\n3 min 0.4 km\nO 1l minutos3.4 km",
        )!!
        assertEquals(11, lido.minTrecho)
        assertEquals(3.4, lido.kmTrecho, 0.001)
        assertEquals(3, lido.minEmbarque)
    }

    @Test
    fun `distancia com ponto e virgula duplicados`() {
        // OCR real: "6.,4 km" = 6,4 km.
        val lido = ParserOferta.ler(
            "R\$ 14,37\nEst. de R\$1,87/km\n4 min 1.3 km\nO 1l minutos • 6.,4 km",
        )!!
        assertEquals(11, lido.minTrecho)
        assertEquals(6.4, lido.kmTrecho, 0.001)
    }

    @Test
    fun `embarque de zero km com convite classifica`() {
        // OCR real de 25/11 12:28: motorista já no ponto, embarque "O lmin
        // 0 km". O R$ 49,72 no topo é o ganho do dia; a oferta é R$ 8,38.
        val lido = ParserOferta.ler(
            "PV\n30°\nG\nR\$ 49,72\nBR-290\nP\n^ l-7 min\n" +
                "2 Comfort Exclusivo\nR\$ 8,38\nEst. de R\$2,99/km\nO lmin 0 km\n" +
                "* 4,97 (684)\nRua Dom Pedro II, Higienópolis\n" +
                "10 minutos• 2.8 km\nAceitar",
        )!!
        assertEquals(8.38, lido.valor, 0.001)
        assertEquals(2.8, lido.kmTrecho, 0.001)
        assertEquals(10, lido.minTrecho)
        assertEquals(0.0, lido.kmEmbarque!!, 0.001)
        assertEquals(1, lido.minEmbarque)
    }

    @Test
    fun `zero km sem convite nao classifica`() {
        // Ganhos do dia e navegação: par de 0 km + trecho, mas nenhum botão
        // de aceitar e nenhuma tarifa. Não é oferta.
        assertNull(ParserOferta.ler("R\$ 65,32 HOJE\n1 min 0 km\n5 min 2,8 km"))
    }

    @Test
    fun `zero km sozinho nao conta como par para a ia`() {
        assertEquals(false, ParserOferta.temPar("R\$ 65,32 HOJE\n1 min 0 km"))
        assertEquals(true, ParserOferta.temPar("R\$ 65,32 HOJE\n1 min 0 km\n5 min 2,8 km"))
    }
}
