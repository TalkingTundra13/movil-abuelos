package org.abueloos.os;

import java.util.List;

import static org.abueloos.os.AskIntents.*;

/** Local interpretation of Italian questions. No changes to the actions or their confirmations. */
final class ItalianIntents {
    private ItalianIntents() {}

    private static Match answer(Kind kind) { return new Match(kind, -1, false); }

    static Match match(List<String> w, List<Person> people) {
        if (hasAny(w, "dove sono", "dove mi trovo", "mi sono perso", "mi sono persa", "che via e questa",
                "in che via sono", "sono smarrito", "sono smarrita")) return answer(Kind.WHERE);
        if (hasAny(w, "sono cadut*", "non mi alzo", "non posso alzarmi", "non riesco ad alzarmi",
                "sto male", "mi sento male", "mi sento malissimo", "ho un dolore", "mi fa male",
                "non respiro", "non riesco a respirare", "ho le vertigini", "mi gira la testa",
                "soccorso", "emergenza", "ambulanza", "112", "centododici")) return answer(Kind.HELP);
        if (hasAny(w, "chiamami", "chiama", "chiamare", "telefona", "telefonare", "parlare con", "chiameresti",
                "metti in contatto con", "fai una chiamata")) {
            if (hasAny(w, "non", "annulla", "nessuno", "lascia stare")) return answer(Kind.UNKNOWN);
            int who = uniqueContact(w, people);
            return who < 0 ? answer(Kind.CALL_WHO) : new Match(Kind.CALL, who, false);
        }
        if (hasAny(w, "aiuto", "aiutami", "ho bisogno di aiuto")) return answer(Kind.HELP);
        if (hasAny(w, "torcia", "luce", "pila")) {
            if (hasAny(w, "spegni*", "spegnere", "togli", "disattiva")) return answer(Kind.TORCH_OFF);
            if (hasAny(w, "torcia", "accendi*", "accendere", "attiva", "fammi luce")) return answer(Kind.TORCH_ON);
        }
        if (hasAny(w, "ripeti*", "ripetere", "di nuovo", "piu piano", "piu lento", "non ho capito",
                "non ho sentito", "cosa hai detto", "che hai detto")) return answer(Kind.REPEAT);
        if (hasAny(w, "farmac*", "medicin*", "medicament*", "compress*", "pillol*", "pastigli*",
                "cosa devo prendere", "ho gia preso", "sciroppo")) return answer(Kind.MEDS);
        if (hasAny(w, "messagg*", "chiamate perse", "chiamata persa", "chi mi ha chiamato",
                "sms", "avvis*", "whatsapp")) return answer(Kind.MESSAGES);
        if (hasAny(w, "meteo", "che tempo", "il tempo", "previsioni", "piov*", "pioggia", "nevica*", "neve",
                "temporale", "sole", "vento", "freddo", "caldo", "ombrello", "temperatura", "gradi"))
            return new Match(Kind.WEATHER, -1, hasPhrase(w, "domani"));
        if (hasAny(w, "notizie", "giornale", "ultim ora", "telegiornale", "novita", "cronaca")) return answer(Kind.NEWS);
        if (hasAny(w, "batteria", "carica", "caricare", "ricaricare")) return answer(Kind.BATTERY);
        int part = hasAny(w, "mattina", "mattino", "stamattina", "stamane") ? PART_MORNING
                : hasAny(w, "pomeriggio") ? PART_AFTERNOON
                : hasAny(w, "sera", "stasera", "notte", "stanotte") ? PART_NIGHT : PART_NONE;
        int ahead = hasAny(w, "dopodomani", "dopo domani") ? 2 : hasPhrase(w, "domani") ? 1 :
                hasAny(w, "oggi", "stamattina", "stamane", "stasera", "stanotte", "questo pomeriggio",
                        "questa mattina", "questa sera", "questa notte") ? 0 : -1;
        String[] days = {"lunedi","martedi","mercoledi","giovedi","venerdi","sabato","domenica"};
        int weekday = 0;
        for (int i = 0; i < days.length; i++) if (hasPhrase(w, days[i])) weekday = i + 1;
        if (!hasAny(w, "dolore", "febbre", "paura", "mi sento solo", "mi sento sola") &&
                (hasAny(w, "agenda", "calendario", "appuntament*", "impegn*", "visita", "dentista", "compleanno",
                        "quando devo", "quando ho", "a che ora ho", "ho il medico", "ho il dottore")
                 || ((ahead >= 0 || weekday != 0 || hasPhrase(w, "settimana"))
                        && hasAny(w, "cosa ho", "che ho", "che cosa c e", "cosa devo fare", "ho qualcosa"))))
            return new Match(Kind.AGENDA, -1, ahead == 1, ahead, weekday, part);
        if (hasAny(w, "buongiorno", "buon giorno", "riepilogo", "la mia giornata", "come sara la giornata"))
            return answer(Kind.SUMMARY);
        boolean time = hasAny(w, "ora", "ore", "orario", "orologio");
        boolean date = hasAny(w, "giorno", "data", "mese", "che anno", "quanti ne abbiamo");
        if (date && time) return answer(Kind.TIME_AND_DATE);
        if (time) return answer(Kind.TIME);
        if (date) return answer(Kind.DATE);
        if (hasAny(w, "radio", "stazione radio", "ascoltare la musica")) return answer(Kind.RADIO);
        if (hasAny(w, "cosa posso chiederti", "che posso chiederti", "come funziona", "cosa puoi fare",
                "guida", "cosa sai fare", "cosa ti posso chiedere", "come si usa")) return answer(Kind.CAPABILITIES);
        if (hasAny(w, "grazie", "ti ringrazio")) return answer(Kind.THANKS);
        if (hasAny(w, "ciao", "salve", "buonasera", "buona sera", "buonanotte")) return answer(Kind.GREETING);
        return answer(Kind.UNKNOWN);
    }

    /** Never guess between two people with the same name or relationship. */
    private static int uniqueContact(List<String> words, List<Person> people) {
        int found = -1;
        for (Person p : people) {
            String name = normalize(p.name);
            String role = normalize(p.relation);
            boolean named = !name.isEmpty() && hasPhrase(words, name);
            boolean related = !role.isEmpty() && !"famiglia".equals(role) && hasPhrase(words, role);
            if (!named && !related) continue;
            if (found >= 0) return -1;
            found = p.index;
        }
        return found;
    }
}
