package com.legx.scanner;

import android.graphics.Bitmap;
import android.graphics.Rect;
import com.google.mlkit.vision.text.Text;
import java.util.ArrayList;
import java.util.List;

/** Name cells in Last War: Classifica della forza, Potenza tab. */
public final class NameScan {
    private NameScan() {}
    public static Bitmap crop(Bitmap screen) {
        // Badges end at x~36%; power starts beyond x~75%. Header ends at y~19%.
        int left=Math.round(screen.getWidth()*0.375f), right=Math.round(screen.getWidth()*0.75f);
        int top=Math.round(screen.getHeight()*0.195f), bottom=Math.round(screen.getHeight()*0.87f);
        Bitmap names=Bitmap.createBitmap(screen,left,top,right-left,bottom-top);
        // Small shared screenshots need the same readable text size as a live phone capture.
        if(names.getWidth()<400){
            Bitmap enlarged=Bitmap.createScaledBitmap(names,names.getWidth()*2,names.getHeight()*2,true);
            if(enlarged!=names)names.recycle();
            names=enlarged;
        }
        return names;
    }
    public static List<LeaderboardParser.Word> words(Text result) {
        List<LeaderboardParser.Word> words=new ArrayList<>();
        for(var block:result.getTextBlocks())for(var line:block.getLines())for(var element:line.getElements()){
            Rect box=element.getBoundingBox();
            if(box!=null)words.add(new LeaderboardParser.Word(element.getText(),box.left,box.centerX(),box.centerY(),Math.max(12,box.height())));
        }
        return words;
    }
    public record AccurateName(String name,List<String> alternatives,String thumbnail) {}
    /** Run on a worker thread: original pass, isolated high-contrast rows, confirmation if needed. */
    public static List<AccurateName> readAccurately(com.google.mlkit.vision.text.TextRecognizer recognizer,
            Bitmap column,java.util.function.BooleanSupplier active) throws Exception {
        var baseline=com.google.android.gms.tasks.Tasks.await(recognizer.process(
            com.google.mlkit.vision.common.InputImage.fromBitmap(column,0)),25,java.util.concurrent.TimeUnit.SECONDS);
        List<Rect> boxes=new ArrayList<>();
        for(var block:baseline.getTextBlocks())for(var line:block.getLines())
            if(line.getBoundingBox()!=null)boxes.add(new Rect(line.getBoundingBox()));
        boxes.sort(java.util.Comparator.comparingInt(Rect::centerY));
        List<Rect> rows=new ArrayList<>();
        for(Rect box:boxes){
            Rect last=rows.isEmpty()?null:rows.get(rows.size()-1);
            if(last!=null && Math.abs(last.centerY()-box.centerY())<Math.max(last.height(),box.height())*.6f)last.union(box);
            else rows.add(box);
        }
        List<AccurateName> out=new ArrayList<>();List<LeaderboardParser.Word> originalWords=words(baseline);
        for(Rect box:rows){
            if(!active.getAsBoolean())break;
            List<LeaderboardParser.Word> rowWords=new ArrayList<>();
            for(var word:originalWords)if(word.cy()>=box.top-2 && word.cy()<=box.bottom+2)rowWords.add(word);
            String original=LeaderboardParser.extractNameColumn(rowWords).stream().map(LeaderboardParser.Reading::name)
                .collect(java.util.stream.Collectors.joining(" "));
            String contrast=readRow(recognizer,column,box,2), confirmation="";
            if(!NameConsensus.glyphs(original).equals(NameConsensus.glyphs(contrast)) && active.getAsBoolean())
                confirmation=readRow(recognizer,column,box,3);
            var choice=NameConsensus.choose(original,contrast,confirmation);
            if(choice.name().isBlank())continue;
            String thumbnail="";
            if(!choice.alternatives().isEmpty()){
                Bitmap preview=rowImage(column,box,1,false);
                java.io.ByteArrayOutputStream bytes=new java.io.ByteArrayOutputStream();
                preview.compress(Bitmap.CompressFormat.PNG,100,bytes);preview.recycle();
                thumbnail="data:image/png;base64,"+android.util.Base64.encodeToString(bytes.toByteArray(),android.util.Base64.NO_WRAP);
            }
            out.add(new AccurateName(choice.name(),choice.alternatives(),thumbnail));
        }
        return out;
    }
    private static String readRow(com.google.mlkit.vision.text.TextRecognizer recognizer,Bitmap column,Rect box,int scale) throws Exception {
        Bitmap row=rowImage(column,box,scale,true);
        try{
            var result=com.google.android.gms.tasks.Tasks.await(recognizer.process(
                com.google.mlkit.vision.common.InputImage.fromBitmap(row,0)),25,java.util.concurrent.TimeUnit.SECONDS);
            return LeaderboardParser.cleanName(result.getText().replace('\n',' '));
        }finally{row.recycle();}
    }
    private static Bitmap rowImage(Bitmap column,Rect box,int scale,boolean contrast){
        int pad=Math.max(16,box.height()/2), top=Math.max(0,box.top-pad), bottom=Math.min(column.getHeight(),box.bottom+pad);
        Bitmap row=Bitmap.createBitmap(column,0,top,column.getWidth(),bottom-top);
        if(row==column)row=column.copy(Bitmap.Config.ARGB_8888,true);
        if(scale>1){
            Bitmap enlarged=Bitmap.createScaledBitmap(row,row.getWidth()*scale,row.getHeight()*scale,true);
            if(enlarged!=row)row.recycle();row=enlarged;
        }
        if(contrast){
            if(!row.isMutable()){Bitmap mutable=row.copy(Bitmap.Config.ARGB_8888,true);row.recycle();row=mutable;}
            threshold(row);
        }
        return row;
    }
    private static void threshold(Bitmap bitmap){
        int[] pixels=new int[bitmap.getWidth()*bitmap.getHeight()], histogram=new int[256];
        bitmap.getPixels(pixels,0,bitmap.getWidth(),0,0,bitmap.getWidth(),bitmap.getHeight());
        long totalSum=0;
        for(int i=0;i<pixels.length;i++){
            int c=pixels[i],gray=(android.graphics.Color.red(c)*299+android.graphics.Color.green(c)*587+android.graphics.Color.blue(c)*114)/1000;
            pixels[i]=gray;histogram[gray]++;totalSum+=gray;
        }
        long backgroundSum=0;int background=0,best=128;double max=-1;
        for(int i=0;i<256;i++){
            background+=histogram[i];backgroundSum+=(long)i*histogram[i];int foreground=pixels.length-background;
            if(background==0 || foreground==0)continue;
            double delta=(double)backgroundSum/background-(double)(totalSum-backgroundSum)/foreground;
            double variance=(double)background*foreground*delta*delta;
            if(variance>max){max=variance;best=i;}
        }
        for(int i=0;i<pixels.length;i++)pixels[i]=pixels[i]<=best?android.graphics.Color.BLACK:android.graphics.Color.WHITE;
        bitmap.setPixels(pixels,0,bitmap.getWidth(),0,0,bitmap.getWidth(),bitmap.getHeight());
    }
}
