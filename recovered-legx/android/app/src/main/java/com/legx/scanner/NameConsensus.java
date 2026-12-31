package com.legx.scanner;

import java.util.ArrayList;
import java.util.List;

/** Compares OCR passes of the SAME image row, never different players or the roster. */
public final class NameConsensus {
    public record Choice(String name,List<String> alternatives) {}
    static String glyphs(String text){return LeaderboardParser.key(text).replaceAll("\\s+","");}
    public static Choice choose(String original,String contrast,String confirmation){
        String chosen=original;
        if(original.isBlank())chosen=contrast;
        else if(!glyphs(original).equals(glyphs(contrast)) && !contrast.isBlank()
            && LeaderboardParser.key(contrast).equals(LeaderboardParser.key(confirmation)))chosen=contrast;
        List<String> alternatives=new ArrayList<>();
        for(String candidate:new String[]{original,contrast,confirmation}){
            if(candidate==null || candidate.isBlank() || LeaderboardParser.key(candidate).equals(LeaderboardParser.key(chosen)))continue;
            if(alternatives.stream().noneMatch(n->LeaderboardParser.key(n).equals(LeaderboardParser.key(candidate))))alternatives.add(candidate);
        }
        return new Choice(chosen,alternatives);
    }
}
