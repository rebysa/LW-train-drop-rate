package com.legx.scanner;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Geometry-based reading only: never consults the roster or guesses an identity. */
public final class LeaderboardParser {
    private static final Pattern UI = Pattern.compile(
        "(?iu)^(eroe|leggendario|livello|classifica|ranking|rank|punteggio|score|points|punti|ricompense|rewards?|giornalier[oa]|potenza|power|comandante|commander|uccisioni|kills?|donazione|donazioni|donation|sfida|duello|duel|vs|alleanza|alliance|membri|members|indietro|back|totale|total|lv\\.?\\s*\\d+)$");
    private static final Pattern TAG = Pattern.compile("(?iu)^\\s*\\[leg\\s*x]\\s*");
    private static final Pattern BADGE = Pattern.compile("(?iu)^R\\s*[1-5]$");
    private static final Pattern BADGE_PREFIX = Pattern.compile("(?iu)^\\s*R\\s*[1-5](?=\\s|$)\\s*");
    public record Word(String text, float left, float cx, float cy, float height) {}
    public record Reading(String name, Long points) {}
    private static final class Row {
        final List<Word> words = new ArrayList<>();
        float cy, height;
        Row(Word w) { words.add(w); cy=w.cy; height=w.height; }
        void add(Word w) {
            cy=(cy*words.size()+w.cy)/(words.size()+1);
            height=Math.max(height,w.height); words.add(w);
        }
    }
    public static String key(String name) {
        return Normalizer.normalize(name,Normalizer.Form.NFC).trim().replaceAll("\\s+"," ").toLowerCase(Locale.ROOT);
    }
    static String cleanName(String name) {
        String cleaned=TAG.matcher(name).replaceFirst("").trim().replaceAll("\\s+"," ");
        return BADGE_PREFIX.matcher(cleaned).replaceFirst("").trim();
    }
    private static boolean nameWord(String text) {
        return text.codePoints().anyMatch(Character::isLetter) && !BADGE.matcher(text).matches() && !UI.matcher(text).matches()
            && !text.matches("(?iu)^\\[?(leg\\s*x|valhalla|gladiators)\\]?$");
    }
    private static List<Row> rows(List<Word> input) {
        List<Word> sorted=new ArrayList<>(input);
        sorted.sort(Comparator.comparingDouble(Word::cy));
        List<Row> result=new ArrayList<>();
        for(Word w:sorted) {
            Row last=result.isEmpty()?null:result.get(result.size()-1);
            if(last!=null && Math.abs(last.cy-w.cy)<Math.max(last.height,w.height)*0.55f) last.add(w);
            else result.add(new Row(w));
        }
        return result;
    }
    private static String text(Row row, String separator) {
        row.words.sort(Comparator.comparingDouble(Word::left));
        StringBuilder out=new StringBuilder();
        for(Word w:row.words) { if(out.length()>0)out.append(separator);out.append(w.text); }
        return out.toString();
    }
    /** Words already cropped to the Commander cells, excluding avatar, rank and power. */
    public static List<Reading> extractNameColumn(List<Word> words) {
        List<Reading> result=new ArrayList<>();
        for(Row row:rows(words)) {
            String name=cleanName(text(row," "));
            if(name.isBlank() || BADGE.matcher(name).matches())continue;
            result.add(new Reading(name,null));
        }
        return result;
    }
    public static List<Reading> extract(List<Word> words, int width, int height, boolean namesOnly) {
        List<Word> nameWords=new ArrayList<>(), scoreWords=new ArrayList<>();
        for(Word w:words) {
            if(w.cy<height*0.12f || w.cy>height*0.91f)continue;
            float x=w.cx/width;
            if(x>0.66f && w.text.matches("[0-9.,\\s]+")) scoreWords.add(w);
            if(x>0.20f && x<0.70f && !UI.matcher(w.text).matches()
                    && !w.text.matches("(?iu)^\\[?(leg\\s*x|valhalla|gladiators)\\]?$")
                    && (nameWord(w.text) || (x<0.64f && w.text.matches("[0-9]+")))) nameWords.add(w);
        }
        List<Row> names=rows(nameWords), scores=rows(scoreWords);
        List<Reading> result=new ArrayList<>();
        for(Row row:names) {
            String name=cleanName(text(row," "));
            if(!nameWord(name))continue;
            Long points=null;
            float nearest=Float.MAX_VALUE;
            for(Row score:scores) {
                float delta=score.cy-row.cy;
                if(delta < -row.height*0.5f || delta>row.height*2.2f)continue;
                String digits=text(score,"").replaceAll("[^0-9]","");
                if(digits.isEmpty() || digits.length()>16)continue;
                try {
                    long n=Long.parseLong(digits);
                    if(n<0 || n>9007199254740991L)continue;
                    if(Math.abs(delta)<nearest) {nearest=Math.abs(delta);points=n;}
                }catch(NumberFormatException ignored) {}
            }
            if(namesOnly || points!=null)result.add(new Reading(name,points));
        }
        return result;
    }
}
