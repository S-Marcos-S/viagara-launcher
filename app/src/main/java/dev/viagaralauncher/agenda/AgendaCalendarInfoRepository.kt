// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.agenda

import android.content.Context
import dev.viagaralauncher.R
import org.json.JSONArray
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * Provides Catholic Saints (from raw/saints_data.json), Brazilian National Holidays,
 * and Commemorative Dates, matching Big Calendar's HolidayRepository and saints dataset.
 */
object AgendaCalendarInfoRepository {

    private val MONTH_DAY_FORMATTER = DateTimeFormatter.ofPattern("MM-dd")

    @Volatile
    private var cachedSaintsByMonthDay: Map<String, List<AgendaHolidayInfo>>? = null

    private val cachedHolidaysByYear = mutableMapOf<Int, Map<String, List<AgendaHolidayInfo>>>()

    fun getSaintsByMonthDay(context: Context): Map<String, List<AgendaHolidayInfo>> {
        cachedSaintsByMonthDay?.let { return it }

        return synchronized(this) {
            cachedSaintsByMonthDay?.let { return it }
            val loaded = runCatching {
                context.resources.openRawResource(R.raw.saints_data).use { inputStream ->
                    parseSaintsJson(inputStream.bufferedReader().readText())
                }
            }.getOrDefault(emptyMap())
            cachedSaintsByMonthDay = loaded
            loaded
        }
    }

    internal fun parseSaintsJson(jsonString: String): Map<String, List<AgendaHolidayInfo>> {
        val result = mutableMapOf<String, MutableList<AgendaHolidayInfo>>()
        val jsonArray = JSONArray(jsonString)
        for (i in 0 until jsonArray.length()) {
            val obj = jsonArray.optJSONObject(i) ?: continue
            val name = obj.optString("name", "").trim()
            val date = obj.optString("date", "").trim() // MM-dd
            if (name.isEmpty() || date.isEmpty()) continue
            val summary = if (obj.isNull("summary")) null else obj.optString("summary", "").takeIf { it.isNotBlank() && it != "null" }
            val wiki = if (obj.isNull("wikipediaLink")) null else obj.optString("wikipediaLink", "").takeIf { it.isNotBlank() && it != "null" }

            val saint = AgendaHolidayInfo(
                name = name,
                date = date,
                type = AgendaHolidayType.SAINT,
                summary = summary,
                wikipediaLink = wiki
            )
            result.getOrPut(date) { mutableListOf() }.add(saint)
        }
        return result
    }

    fun getSaintsForDate(context: Context, date: LocalDate): List<AgendaHolidayInfo> {
        val key = date.format(MONTH_DAY_FORMATTER)
        return getSaintsByMonthDay(context)[key].orEmpty()
    }

    fun getHolidaysAndCommemorativesForDate(date: LocalDate): List<AgendaHolidayInfo> {
        val yearMap = synchronized(cachedHolidaysByYear) {
            cachedHolidaysByYear.getOrPut(date.year) {
                val all = getNationalHolidays(date.year) + getCommemorativeDates(date.year)
                all.groupBy { it.date }
            }
        }
        return yearMap[date.toString()].orEmpty()
    }

    fun getAllInfoForDate(
        context: Context,
        date: LocalDate,
        includeSaints: Boolean = true,
        includeHolidays: Boolean = true
    ): List<AgendaHolidayInfo> {
        val list = mutableListOf<AgendaHolidayInfo>()
        if (includeHolidays) {
            list.addAll(getHolidaysAndCommemorativesForDate(date))
        }
        if (includeSaints) {
            list.addAll(getSaintsForDate(context, date))
        }
        return list
    }

    /**
     * Returns all Catholic saints, national holidays, and commemorative dates across [baseYear]
     * and `[baseYear] + 1` for full-agenda search matching Big Calendar's SearchService.
     */
    fun getAllSearchableCalendarInfos(context: Context, baseYear: Int): List<AgendaHolidayInfo> {
        val holidays = getNationalHolidays(baseYear) +
            getNationalHolidays(baseYear + 1) +
            getCommemorativeDates(baseYear) +
            getCommemorativeDates(baseYear + 1)
        val saints = getSaintsByMonthDay(context).values.flatten()
        return holidays + saints
    }

    internal fun getNationalHolidays(year: Int): List<AgendaHolidayInfo> {
        val easter = getEasterDate(year)
        val goodFriday = easter.minusDays(2)
        val carnavalTuesday = easter.minusDays(47)
        val carnavalMonday = easter.minusDays(48)
        val corpusChristi = easter.plusDays(60)
        val yearStr = year.toString()

        return listOf(
            AgendaHolidayInfo(
                name = "Confraternização Universal",
                date = "$yearStr-01-01",
                type = AgendaHolidayType.NATIONAL,
                summary = "Comemorado em 1º de janeiro, é um feriado nacional que celebra o início de um novo ano civil. É também conhecido mundialmente como o Dia da Confraternização Universal ou Dia da Paz Mundial, instituído pela ONU para promover a harmonia entre as nações.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Confraterniza%C3%A7%C3%A3o_Universal"
            ),
            AgendaHolidayInfo(
                name = "Carnaval",
                date = carnavalMonday.toString(),
                type = AgendaHolidayType.NATIONAL,
                summary = "O Carnaval é a maior festa popular do Brasil, celebrada tradicionalmente nos dias que antecedem a Quarta-feira de Cinzas. Caracteriza-se por desfiles de escolas de samba, blocos de rua, fantasias e manifestações culturais diversas por todo o país.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Carnaval_do_Brasil"
            ),
            AgendaHolidayInfo(
                name = "Carnaval",
                date = carnavalTuesday.toString(),
                type = AgendaHolidayType.NATIONAL,
                summary = "O Carnaval é a maior festa popular do Brasil, celebrada tradicionalmente nos dias que antecedem a Quarta-feira de Cinzas. Caracteriza-se por desfiles de escolas de samba, blocos de rua, fantasias e manifestações culturais diversas por todo o país.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Carnaval_do_Brasil"
            ),
            AgendaHolidayInfo(
                name = "Paixão de Cristo",
                date = goodFriday.toString(),
                type = AgendaHolidayType.NATIONAL,
                summary = "A Paixão de Cristo, ou Sexta-feira Santa, é uma data cristã que relembra a crucificação e morte de Jesus Cristo. É um dia de reflexão, oração e jejum para os fiéis católicos e ortodoxos, marcando o início das celebrações da Páscoa.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Sexta-feira_Santa"
            ),
            AgendaHolidayInfo(
                name = "Tiradentes",
                date = "$yearStr-04-21",
                type = AgendaHolidayType.NATIONAL,
                summary = "Homenageia Joaquim José da Silva Xavier, o Tiradentes, patrono cívico do Brasil e herói da Inconfidência Mineira. Ele foi executado em 21 de abril de 1792 por lutar contra o domínio colonial português e pela independência do país.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Tiradentes"
            ),
            AgendaHolidayInfo(
                name = "Dia do Trabalho",
                date = "$yearStr-05-01",
                type = AgendaHolidayType.NATIONAL,
                summary = "Celebrado mundialmente em 1º de maio, o Dia do Trabalhador homenageia as lutas históricas da classe trabalhadora por melhores condições de trabalho e direitos trabalhistas. No Brasil, foi oficializado como feriado nacional em 1924.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Dia_Mundial_do_Trabalho"
            ),
            AgendaHolidayInfo(
                name = "Corpus Christi",
                date = corpusChristi.toString(),
                type = AgendaHolidayType.NATIONAL,
                summary = "Festa religiosa da Igreja Católica destinada a celebrar o mistério da eucaristia, o sacramento do corpo e do sangue de Jesus Cristo. A celebração ocorre sempre em uma quinta-feira e é famosa pela confecção de belos tapetes coloridos nas ruas.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Corpus_Christi"
            ),
            AgendaHolidayInfo(
                name = "Independência do Brasil",
                date = "$yearStr-09-07",
                type = AgendaHolidayType.NATIONAL,
                summary = "Marca a proclamação da independência do Brasil em relação a Portugal, realizada em 7 de setembro de 1822 por Dom Pedro I às margens do Rio Ipiranga. É a principal data cívica do país, com desfiles militares celebrados nacionalmente.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Independ%C3%AAncia_do_Brasil"
            ),
            AgendaHolidayInfo(
                name = "Nossa Sr.a Aparecida - Padroeira do Brasil",
                date = "$yearStr-10-12",
                type = AgendaHolidayType.NATIONAL,
                summary = "Feriado que celebra Nossa Senhora da Conceição Aparecida, padroeira do Brasil. A data homenageia a imagem de terracota da Virgem Maria encontrada por pescadores no Rio Paraíba do Sul em 1717, coincidindo também com as comemorações do Dia das Crianças.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Nossa_Senhora_Aparecida"
            ),
            AgendaHolidayInfo(
                name = "Finados",
                date = "$yearStr-11-02",
                type = AgendaHolidayType.NATIONAL,
                summary = "O Dia de Finados é uma data dedicada à memória e homenagem aos entes queridos que já faleceram. É um dia de visitas a cemitérios, orações e reflexão espiritual em diversas tradições religiosas, especialmente no catolicismo.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Dia_de_Finados"
            ),
            AgendaHolidayInfo(
                name = "Proclamação da República",
                date = "$yearStr-11-15",
                type = AgendaHolidayType.NATIONAL,
                summary = "Celebra o dia 15 de novembro de 1889, data em que o marechal Deodoro da Fonseca liderou um golpe militar que derrubou a monarquia constitucional do Império do Brasil e instituiu a forma republicana presidencialista de governo.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Proclama%C3%A7%C3%A3o_da_Rep%C3%BAblica_do_Brasil"
            ),
            AgendaHolidayInfo(
                name = "Dia Nacional de Zumbi e da Consciência Negra",
                date = "$yearStr-11-20",
                type = AgendaHolidayType.NATIONAL,
                summary = "Celebrado em 20 de novembro, marca a data da morte de Zumbi dos Palmares, líder do maior quilombo do período colonial. O feriado nacional promove a reflexão sobre a resistência negra, a riqueza da cultura afro-brasileira e o combate ao racismo.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Dia_Nacional_da_Consci%C3%AAncia_Negra"
            ),
            AgendaHolidayInfo(
                name = "Natal",
                date = "$yearStr-12-25",
                type = AgendaHolidayType.NATIONAL,
                summary = "Festa cristã que celebra o nascimento de Jesus de Nazaré. É um momento tradicional de reunião familiar, troca de presentes e ceia, simbolizando a paz, a fraternidade e a união entre as pessoas ao redor do mundo.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Natal"
            )
        )
    }

    internal fun getCommemorativeDates(year: Int): List<AgendaHolidayInfo> {
        val mothersDay = getSecondSundayOfMonth(year, 5)
        val fathersDay = getSecondSundayOfMonth(year, 8)
        val yearStr = year.toString()

        return listOf(
            AgendaHolidayInfo(
                name = "Dia Internacional da Mulher",
                date = "$yearStr-03-08",
                type = AgendaHolidayType.COMMEMORATIVE,
                summary = "Celebrado mundialmente em 8 de março, destaca a luta histórica das mulheres por igualdade de direitos, melhores condições de trabalho e fim da violência de gênero. É uma data de conscientização social e celebração de conquistas femininas.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Dia_Internacional_da_Mulher"
            ),
            AgendaHolidayInfo(
                name = "Dia das Mães",
                date = mothersDay.toString(),
                type = AgendaHolidayType.COMMEMORATIVE,
                summary = "Celebrado no segundo domingo de maio, é uma data especial para homenagear o amor, a dedicação e a importância de todas as mães e figuras maternas na estrutura familiar e na sociedade. É uma das celebrações mais tradicionais do país.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Dia_das_M%C3%A3es"
            ),
            AgendaHolidayInfo(
                name = "Dia dos Namorados",
                date = "$yearStr-06-12",
                type = AgendaHolidayType.COMMEMORATIVE,
                summary = "Comemorado em 12 de junho na véspera do Dia de Santo António, o Dia dos Namorados no Brasil celebra a união amorosa entre casais, com troca de presentes, cartões e gestos de carinho, fomentando o afeto e o romantismo.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Dia_dos_Namorados"
            ),
            AgendaHolidayInfo(
                name = "Dia do Amigo",
                date = "$yearStr-07-20",
                type = AgendaHolidayType.COMMEMORATIVE,
                summary = "Celebrado em 20 de julho, o Dia do Amigo promove a amizade, o companheirismo e a fraternidade entre as pessoas. A data coincide com o dia em que o homem pisou na Lua em 1969, simbolizando a união e a superação de barreiras da humanidade.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Dia_do_Amigo"
            ),
            AgendaHolidayInfo(
                name = "Dia dos Pais",
                date = fathersDay.toString(),
                type = AgendaHolidayType.COMMEMORATIVE,
                summary = "Celebrado no segundo domingo de agosto, o Dia dos Pais homenageia a figura paterna e o papel essencial do pai na criação e orientação dos filhos, fortalecendo os laços familiares de afeto, gratidão e respeito.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Dia_dos_Pais"
            ),
            AgendaHolidayInfo(
                name = "Dia das Crianças",
                date = "$yearStr-10-12",
                type = AgendaHolidayType.COMMEMORATIVE,
                summary = "Celebrado no dia 12 de outubro, o Dia das Crianças homenageia a infância e busca conscientizar a sociedade sobre os direitos de proteção, saúde e educação de crianças e adolescentes. Coincide com o feriado de Nossa Senhora Aparecida.",
                wikipediaLink = "https://pt.wikipedia.org/wiki/Dia_das_Crian%C3%A7as"
            )
        )
    }

    private fun getEasterDate(year: Int): LocalDate {
        val a = year % 19
        val b = year / 100
        val c = year % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val month = (h + l - 7 * m + 114) / 31
        val day = ((h + l - 7 * m + 114) % 31) + 1
        return LocalDate.of(year, month, day)
    }

    private fun getSecondSundayOfMonth(year: Int, month: Int): LocalDate {
        var date = LocalDate.of(year, month, 1)
        while (date.dayOfWeek != DayOfWeek.SUNDAY) {
            date = date.plusDays(1)
        }
        return date.plusDays(7)
    }
}
