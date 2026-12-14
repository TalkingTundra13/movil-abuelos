package org.abueloos.os;

import java.time.*;
import java.util.*;
import static org.abueloos.os.AskIntents.*;

/** Run with tools/italian_selftest.sh. Synthetic requests exercise only pure Java logic. */
public final class ItalianSelfTest {
    private static int checks;
    private static void check(boolean ok, String label) {
        checks++;
        if (!ok) throw new AssertionError(label);
    }
    private static void kind(String phrase, Kind expected) {
        Match result = match(phrase, Collections.emptyList());
        check(result.kind == expected, phrase + " -> " + result.kind);
    }
    public static void main(String[] args) {
        Language.select("it");
        check(ItalianReceipt.show("Botón «Musica» puesto en inicio").equals("Pulsante «Musica» aggiunto all’inizio"), "receipt");
        check(ItalianReceipt.show("No se pudo abrir Prova.").equals("Non posso aprire Prova."), "target label");
        check(ItalianReceipt.show("Test preservato").equals("Test preservato"), "unknown receipt");
        kind("Guida", Kind.CAPABILITIES);
        kind("Meteo", Kind.WEATHER);
        kind("Notizie", Kind.NEWS);
        kind("Che giorno è?", Kind.DATE);
        kind("Cosa posso chiederti?", Kind.CAPABILITIES);
        kind("Che ore sono?", Kind.TIME);
        kind("Che giorno e che ora è?", Kind.TIME_AND_DATE);
        kind("Buongiorno", Kind.SUMMARY);
        kind("Mi dici le medicine di oggi?", Kind.MEDS);
        kind("Chi mi ha chiamato?", Kind.MESSAGES);
        kind("Accendi la torcia", Kind.TORCH_ON);
        kind("Spegni la luce", Kind.TORCH_OFF);
        kind("Sono caduta", Kind.HELP);
        kind("Chiama il 112", Kind.HELP);
        kind("Dove mi trovo?", Kind.WHERE);
        kind("Ripeti", Kind.REPEAT);
        kind("Accendi la radio", Kind.RADIO);
        kind("Non chiamare", Kind.UNKNOWN);
        kind("Quanta batteria mi resta?", Kind.BATTERY);
        kind("Grazie!", Kind.THANKS);
        kind("Ciao", Kind.GREETING);
        kind("Chiama", Kind.CALL_WHO);
        check(match("Domani piove?", List.of()).tomorrow, "tomorrow");
        Match a = match("Che appuntamenti ho giovedì pomeriggio?", List.of());
        check(a.kind == Kind.AGENDA && a.weekday == 4 && a.part == PART_AFTERNOON, "weekday");
        check(match("Cosa ho dopodomani?", List.of()).dayAhead == 2, "day after tomorrow");
        List<Person> people = List.of(new Person(0, "Anna", "figlia"), new Person(1,"Maria", "figlia"));
        check(match("Chiama Maria", people).contactIndex == 1, "unique contact");
        check(match("Chiama mia figlia", people).kind == Kind.CALL_WHO, "ambiguous");
        check(match("Non chiamare Anna", people).kind != Kind.CALL, "negation");
        check(match("Mi sento male, chiama Anna",people).kind == Kind.HELP, "prioritize help");
        check(AskSafetyRules.match("Non riesco ad alzarmi").serious, "fall");
        check(AskSafetyRules.match("Non posso alzare la tapparella") == null, "unrelated");
        check(AskSafetyRules.match("Chiama l’ambulanza").serious, "urgent");
        check(AskSafetyRules.match("Mi hanno chiesto il codice").kind.equals("estafa"), "safety");
        check(AskSafetyRules.match("Ho visto un’ambulanza") == null, "unrelated ambulance");
        check(AskSayings.spokenTime(0,0).equals("È mezzanotte."), "midnight");
        check(AskSayings.spokenTime(12,0).equals("È mezzogiorno."), "midday");
        check(AskSayings.spokenTime(1,30).contains("l’una e mezza"), "one");
        check(AskSayings.spokenTime(17,45).contains("le sei meno un quarto"), "quarter");
        LocalDate day = LocalDate.of(2026,12,14);
        check(AskSayings.spokenDate(day).contains("lunedì 14 dicembre"), "date");
        check(AskSayings.pills(List.of(new AskSayings.Pill(9,0,"Prova",false,false)),day.atTime(11,0)).contains("non ho ricevuto"), "no confirmation");
        check(AskSayings.notices(List.of(new AskSayings.Notice(true,"Anna","09:00",2,"")),1).contains("chiamate perse"), "missed");
        check(AskSayings.capabilities("").contains("pulsante verde"), "capabilities");
        check(AskForecast.spoken(new AskForecast.Day(3,10,"nubes y claros","por la tarde",false,false,8,"nieve"), false,"").contains("nel pomeriggio"), "forecast");
        check(AskRss.spoken(List.of("Prova"), "Test").startsWith("Le notizie di Test"), "headlines");
        check(AskRss.spoken(List.of(), "").contains("Riprova"), "offline");
        check(WebRules.searchUrl("prova").contains("kl=it-it"), "web locale");
        ZonedDateTime now = day.atTime(9,15).atZone(ZoneId.of("Europe/Rome"));
        check(EventSayings.cardKicker(day.plusDays(1), LocalTime.NOON, now).equals("DOMANI 12:00"), "agenda");
        check(EventSayings.arrival(EventRules.Kind.DAY_BEFORE, "Prova", "Roma", day.plusDays(1),
                LocalTime.of(9,0),now).contains("domani, martedì, alle nove"), "spoken agenda");
        check(EventSayings.said("14/12/2026").contains("dicembre"), "spoken date");
        check(EventSayings.timeLeft(90).contains("un’ora e mezza"), "relative time");
        for (int h = 0; h < 24; h++) for (int m = 0; m < 60; m++) {
            Calendar c = new GregorianCalendar(2026,11,14,h,m);
            check(SpokenTime.timeSentence(c).equals(AskSayings.spokenTime(h,m)), "clock " + h + "/" + m);
        }
        for (String code : new String[]{"es", "de", "fr", ""}) {
            Language.select(code);
            kind("¿Qué día es hoy?", Kind.DATE);
            check(AskSayings.spokenTime(12,0).startsWith("Son las doce"), "Spanish default");
            check(WebRules.searchUrl("pregunta").contains("kl=es-es"), "Spanish search");
        }
        System.out.println(checks + " checks, 0 failed");
    }
}
