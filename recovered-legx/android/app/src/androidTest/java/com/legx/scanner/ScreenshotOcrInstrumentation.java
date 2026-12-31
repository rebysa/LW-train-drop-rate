package com.legx.scanner;

import android.app.Activity;
import android.app.Instrumentation;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;

/** Runs the production crop + bundled ML Kit + parser on user-provided fixtures. */
public class ScreenshotOcrInstrumentation extends Instrumentation {
    private boolean experiment;
    @Override public void onCreate(Bundle arguments){super.onCreate(arguments);experiment="true".equals(arguments.getString("experiment"));start();}
    @Override public void onStart(){
        Bundle report=new Bundle();
        var recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
        try {
            if(experiment){runExperiment(recognizer,report);finish(Activity.RESULT_OK,report);return;}
            long started=android.os.SystemClock.elapsedRealtime();
            ScanStore.clear(true);
            for(String file:List.of("strength-top.jpeg","strength-middle.jpeg")){
                Bitmap screen;
                try(var input=getContext().getAssets().open(file)){screen=BitmapFactory.decodeStream(input);}
                Bitmap names=NameScan.crop(screen);
                var readings=NameScan.readAccurately(recognizer,names,()->true);
                List<String> found=new ArrayList<>();
                for(var reading:readings){found.add(reading.name());ScanStore.addReviewedName(reading.name(),reading.alternatives(),reading.thumbnail());}
                report.putString(file,new JSONArray(found).toString());
                names.recycle();screen.recycle();
                if(found.size()!=8)throw new AssertionError("Expected 8 visible names in "+file+", got "+found);
                for(String name:found){
                    if(name.matches("(?iu).*\\bR[1-5]\\b.*") || name.matches("[0-9.,\\s]+"))
                        throw new AssertionError("Non-name content: "+name);
                }
            }
            List<String> combined=ScanStore.readings().stream().map(ScanStore.Entry::name).toList();
            report.putString("combined",new JSONArray(combined).toString());
            if(combined.size()!=14)throw new AssertionError("Expected 14 distinct names, got "+combined);
            if(!combined.contains("yuki09afll") || !combined.contains("Eltoto6"))throw new AssertionError("Expected exact nickname and no inserted space: "+combined);
            report.putLong("duration_ms",android.os.SystemClock.elapsedRealtime()-started);
            JSONArray reviews=new JSONArray();
            for(var review:ScanStore.nameReviews()){
                if(!review.thumbnail().startsWith("data:image/png;base64,"))throw new AssertionError("Missing source crop for uncertain reading");
                reviews.put(new org.json.JSONObject().put("name",review.name()).put("alternatives",new JSONArray(review.alternatives())));
            }
            report.putString("reviews",reviews.toString());
            ScanService.persist(getTargetContext());
            ScanStore.clear(true);ScanService.restore(getTargetContext());
            if(ScanStore.readings().size()!=14 || ScanStore.nameReviews().size()!=2)
                throw new AssertionError("Names/review crops did not survive persistence");
            report.putString("persistence","PASS");
            report.putString("result","PASS");
            finish(Activity.RESULT_OK,report);
        }catch(Throwable error){
            report.putString("result","FAIL: "+error);
            finish(Activity.RESULT_CANCELED,report);
        }finally{recognizer.close();}
    }
    private void runExperiment(com.google.mlkit.vision.text.TextRecognizer recognizer,Bundle report) throws Exception {
        for(String file:List.of("strength-top.jpeg","strength-middle.jpeg")){
            Bitmap screen;
            try(var input=getContext().getAssets().open(file)){screen=BitmapFactory.decodeStream(input);}
            Bitmap column=NameScan.crop(screen);
            var base=Tasks.await(recognizer.process(InputImage.fromBitmap(column,0)),40,TimeUnit.SECONDS);
            List<android.graphics.Rect> boxes=new ArrayList<>();
            for(var block:base.getTextBlocks())for(var line:block.getLines())if(line.getBoundingBox()!=null)boxes.add(new android.graphics.Rect(line.getBoundingBox()));
            boxes.sort(java.util.Comparator.comparingInt(android.graphics.Rect::centerY));
            List<android.graphics.Rect> rows=new ArrayList<>();
            for(var box:boxes){
                var last=rows.isEmpty()?null:rows.get(rows.size()-1);
                if(last!=null && Math.abs(last.centerY()-box.centerY())<Math.max(last.height(),box.height())*.6f)last.union(box);else rows.add(box);
            }
            for(int mode=0;mode<4;mode++){
                JSONArray found=new JSONArray();
                for(var box:rows){
                    int pad=Math.max(16,box.height()/2), top=Math.max(0,box.top-pad), bottom=Math.min(column.getHeight(),box.bottom+pad);
                    Bitmap row=Bitmap.createBitmap(column,0,top,column.getWidth(),bottom-top);
                    Bitmap enlarged=Bitmap.createScaledBitmap(row,row.getWidth()*((mode==1 || mode==3)?3:2),row.getHeight()*((mode==1 || mode==3)?3:2),mode!=1);
                    if(enlarged!=row)row.recycle();
                    if(mode>=2)threshold(enlarged);
                    var recognized=Tasks.await(recognizer.process(InputImage.fromBitmap(enlarged,0)),40,TimeUnit.SECONDS);
                    String name=LeaderboardParser.cleanName(recognized.getText().replace('\n',' '));
                    float confidence=1f;
                    for(var block:recognized.getTextBlocks())for(var line:block.getLines())confidence=Math.min(confidence,line.getConfidence());
                    found.put(new org.json.JSONObject().put("name",name).put("confidence",confidence));enlarged.recycle();
                }
                report.putString(file+"-row-"+mode,found.toString());
            }
            column.recycle();screen.recycle();
        }
        report.putString("result","EXPERIMENT_DONE");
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
