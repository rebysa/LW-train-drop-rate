package com.legx.scanner;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** One entry per exact normalized name; scores never identify a person. */
public final class ScanStore {
    public record Entry(String name, Long points, int observations, boolean uncertain) {}
    public record NameReview(String name,List<String> alternatives,String thumbnail) {}
    private static final Map<String,NameReview> reviews=new LinkedHashMap<>();
    private static final class Counter {
        final String display;
        int observations;
        final Map<Long,Integer> scores=new LinkedHashMap<>();
        Counter(String display) {this.display=display;}
    }
    private static final Map<String,Counter> entries=new LinkedHashMap<>();
    public static volatile String status="Pronto";
    public static volatile boolean namesOnly;
    public static volatile int frames;
    public static synchronized void clear(boolean onlyNames) {
        entries.clear(); reviews.clear(); frames=0; namesOnly=onlyNames; status="Apri la classifica da leggere";
    }
    public static synchronized void add(String name, Long points) {
        String key=LeaderboardParser.key(name);
        if(key.isEmpty())return;
        Counter c=entries.computeIfAbsent(key,k->new Counter(name.trim()));
        c.observations++;
        if(points!=null)c.scores.merge(points,1,Integer::sum);
    }
    public static synchronized void addReviewedName(String name,List<String> alternatives,String thumbnail){
        add(name,null);restoreReview(name,alternatives,thumbnail);
    }
    public static synchronized void restoreReview(String name,List<String> alternatives,String thumbnail){
        if(!alternatives.isEmpty())reviews.put(LeaderboardParser.key(name),new NameReview(name,new ArrayList<>(alternatives),thumbnail));
    }
    public static synchronized List<NameReview> nameReviews(){return new ArrayList<>(reviews.values());}
    public static synchronized List<Entry> readings() {
        List<Entry> out=new ArrayList<>();
        for(Counter c:entries.values()) {
            Long best=null; int support=0;
            for(Map.Entry<Long,Integer> score:c.scores.entrySet())
                if(score.getValue()>support) {best=score.getKey();support=score.getValue();}
            out.add(new Entry(c.display,best,c.observations,c.scores.size()>1 || reviews.containsKey(LeaderboardParser.key(c.display))));
        }
        return out;
    }
    public static synchronized void restore(List<Entry> saved, boolean onlyNames, int count) {
        clear(onlyNames); frames=count;
        for(Entry e:saved){add(e.name,e.points);}
        status="Ultima scansione recuperata · verifica i nomi";
    }
}
