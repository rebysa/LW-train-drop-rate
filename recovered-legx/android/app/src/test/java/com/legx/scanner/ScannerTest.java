package com.legx.scanner;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.List;

public class ScannerTest {
    private LeaderboardParser.Word word(String s,float x,float y) {
        return new LeaderboardParser.Word(s,x-20,x,y,20);
    }
    @Test public void equalScoresDoNotMergePeople() {
        ScanStore.clear(false);
        ScanStore.add("Mario",1000000L);ScanStore.add("Maria",1000000L);
        ScanStore.add("Mario",1000000L);
        assertEquals(2,ScanStore.readings().size());
        assertEquals(2,ScanStore.readings().get(0).observations());
    }
    @Test public void symbolsUnicodeAndSpacesPreserveIdentities() {
        ScanStore.clear(true);
        for(String name:List.of("AB-CD","ABCD","李明","王明","L i l i u m","Lilium")) ScanStore.add(name,null);
        assertEquals(6,ScanStore.readings().size());
        ScanStore.add(" ab-cd ",null);
        assertEquals(6,ScanStore.readings().size());
    }
    @Test public void conflictingScoresAreFlagged() {
        ScanStore.clear(false);
        ScanStore.add("Maria",1000000L);ScanStore.add("Maria",1100000L);ScanStore.add("Maria",1000000L);
        assertEquals(Long.valueOf(1000000),ScanStore.readings().get(0).points());
        assertTrue(ScanStore.readings().get(0).uncertain());
    }
    @Test public void namesCanBeReadWithoutAnyScore() {
        List<LeaderboardParser.Word> words=List.of(word("Maria",400,400),word("Mario",400,600));
        var names=LeaderboardParser.extract(words,1000,1000,true);
        assertEquals(2,names.size());assertNull(names.get(0).points());
        assertTrue(LeaderboardParser.extract(words,1000,1000,false).isEmpty());
    }
    @Test public void equalPointsOnDifferentRowsSurviveParsing() {
        var words=List.of(word("Maria",400,400),word("1.000.000",800,410),word("Mario",400,600),word("1.000.000",800,610));
        var result=LeaderboardParser.extract(words,1000,1000,false);
        assertEquals(2,result.size());assertEquals("Maria",result.get(0).name());
        assertEquals("Mario",result.get(1).name());assertEquals(result.get(0).points(),result.get(1).points());
    }
    @Test public void scoreCanExceedNineDigitsAndNicknameIsNotStripped() {
        var result=LeaderboardParser.extract(List.of(word("WAR",300,400),word("King",400,400),word("1.234.567.890",800,410)),1000,1000,false);
        assertEquals("WAR King",result.get(0).name());assertEquals(Long.valueOf(1234567890L),result.get(0).points());
    }
    @Test public void scoreAtColumnBoundaryIsNotAppendedToName() {
        var result=LeaderboardParser.extract(List.of(word("Maria",400,400),word("1000000",680,400)),1000,1000,true);
        assertEquals(1,result.size());assertEquals("Maria",result.get(0).name());
    }
    @Test public void validLowScoresAndSingleLetterNamesAreNotExcluded() {
        var result=LeaderboardParser.extract(List.of(word("X",400,400),word("42",800,410)),1000,1000,false);
        assertEquals(1,result.size());assertEquals("X",result.get(0).name());assertEquals(Long.valueOf(42),result.get(0).points());
    }
    @Test public void rankBadgesAreNotPartOfNames() {
        for(int rank=1;rank<=5;rank++){
            var result=LeaderboardParser.extractNameColumn(List.of(word("R"+rank,20,100),word("Mattakkio",150,100)));
            assertEquals(1,result.size());assertEquals("Mattakkio",result.get(0).name());
        }
        assertEquals("R3D2",LeaderboardParser.cleanName("R3D2"));
        assertEquals("NurTon",LeaderboardParser.cleanName("R 3 NurTon"));
    }
    @Test public void namesOnlyNeverContainPowerValues() {
        var result=LeaderboardParser.extractNameColumn(List.of(word("SAPIENS",30,100),word("BELLATOR",150,100)));
        assertEquals("SAPIENS BELLATOR",result.get(0).name());assertNull(result.get(0).points());
    }
    @Test public void twoIndependentScalesCanConfirmACharacterReading() {
        var choice=NameConsensus.choose("yukio9aflI","yuki09afll","yuki09afll");
        assertEquals("yuki09afll",choice.name());assertEquals(List.of("yukio9aflI"),choice.alternatives());
    }
    @Test public void extraOcrSpacesDoNotReplaceOriginalSpacing() {
        var choice=NameConsensus.choose("Eltoto6","Eltoto 6","");
        assertEquals("Eltoto6",choice.name());assertEquals(List.of("Eltoto 6"),choice.alternatives());
        assertEquals("L i l i u m",NameConsensus.choose("L i l i u m","Lilium","").name());
    }
    @Test public void unconfirmedCharacterChangesKeepOriginalAndRemainReviewable() {
        var choice=NameConsensus.choose("Maria","Mario","Marla");
        assertEquals("Maria",choice.name());assertEquals(2,choice.alternatives().size());
    }
    @Test public void alternativeReadingsDoNotAddParticipants() {
        ScanStore.clear(true);ScanStore.addReviewedName("Maria",List.of("Mario"),"data:image/png;base64,abc");
        assertEquals(1,ScanStore.readings().size());assertEquals(1,ScanStore.nameReviews().size());
        assertTrue(ScanStore.readings().get(0).uncertain());
        ScanStore.clear(true);assertTrue(ScanStore.nameReviews().isEmpty());
    }
}
