package com.legx.scanner;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.graphics.*;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.WindowManager;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;
import java.util.ArrayList;
import java.util.List;
import org.json.*;

public class ScanService extends Service {
    public static final String START="com.legx.scanner.START", STOP="com.legx.scanner.STOP";
    public static volatile boolean running, busy;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private TextRecognizer recognizer;
    private final java.util.concurrent.ExecutorService ocrExecutor=java.util.concurrent.Executors.newSingleThreadExecutor();
    private long lastFrame;
    private final MediaProjection.Callback callback=new MediaProjection.Callback(){
        @Override public void onStop(){stopSelf();}
    };
    @Override public IBinder onBind(Intent intent){return null;}
    @Override public void onCreate(){
        super.onCreate();
        getSystemService(NotificationManager.class).createNotificationChannel(
            new NotificationChannel("legx_scan","Scansione schermo",NotificationManager.IMPORTANCE_LOW));
        recognizer=TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
    }
    private Notification notification(){
        PendingIntent stop=PendingIntent.getService(this,0,new Intent(this,ScanService.class).setAction(STOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        PendingIntent view=PendingIntent.getActivity(this,1,new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,"legx_scan").setSmallIcon(android.R.drawable.ic_menu_search)
            .setContentTitle("legX · scansione in corso").setContentText("Apri la classifica · Ferma per rivedere i nomi")
            .setContentIntent(view).setOngoing(true).addAction(new Notification.Action.Builder(null,"Ferma",stop).build()).build();
    }
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        if(intent==null)return START_NOT_STICKY;
        if(STOP.equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
        if(!START.equals(intent.getAction()) || running)return START_NOT_STICKY;
        try{
            startForeground(17,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
            Intent data=Build.VERSION.SDK_INT>=33?intent.getParcelableExtra("resultData",Intent.class):intent.getParcelableExtra("resultData");
            int code=intent.getIntExtra("resultCode",0);
            if(code!=Activity.RESULT_OK || data==null)throw new IllegalArgumentException("Cattura non autorizzata");
            ScanStore.clear(intent.getBooleanExtra("namesOnly",false));
            persist(this);
            running=true;busy=false;lastFrame=0;
            BotAccessibilityService.configure(intent.getBooleanExtra("autoScroll",false));
            projection=getSystemService(MediaProjectionManager.class).getMediaProjection(code,data);
            projection.registerCallback(callback,handler);
            DisplayMetrics metrics=new DisplayMetrics();
            ((WindowManager)getSystemService(WINDOW_SERVICE)).getDefaultDisplay().getRealMetrics(metrics);
            reader=ImageReader.newInstance(metrics.widthPixels,metrics.heightPixels,PixelFormat.RGBA_8888,2);
            reader.setOnImageAvailableListener(this::capture,handler);
            display=projection.createVirtualDisplay("legX",metrics.widthPixels,metrics.heightPixels,metrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,reader.getSurface(),null,handler);
            ScanStore.status="Apri la classifica dall’inizio · "+(ScanStore.namesOnly?"solo nomi":"nomi e punti");
        }catch(Exception e){ScanStore.status="Avvio non riuscito: "+e.getMessage();stopSelf();}
        return START_NOT_STICKY;
    }
    private void capture(ImageReader source){
        Bitmap frame=null, recognition=null;
        try(Image image=source.acquireLatestImage()){
            if(image==null || !running || busy || MainActivity.visible || BotAccessibilityService.moving())return;
            long now=SystemClock.elapsedRealtime();
            if(now-lastFrame<850)return;
            busy=true;lastFrame=now;
            Image.Plane plane=image.getPlanes()[0];
            Bitmap padded=Bitmap.createBitmap(plane.getRowStride()/plane.getPixelStride(),image.getHeight(),Bitmap.Config.ARGB_8888);
            padded.copyPixelsFromBuffer(plane.getBuffer());
            frame=Bitmap.createBitmap(padded,0,0,image.getWidth(),image.getHeight());
            if(padded!=frame)padded.recycle();
            Bitmap captured=frame;
            boolean onlyNames=ScanStore.namesOnly;
            recognition=onlyNames?NameScan.crop(captured):captured;
            Bitmap ocrFrame=recognition;
            com.google.android.gms.tasks.Task<?> task;
            if(onlyNames){
                task=com.google.android.gms.tasks.Tasks.call(ocrExecutor,()->NameScan.readAccurately(recognizer,ocrFrame,()->running))
                    .addOnSuccessListener(readings->{
                        if(!running)return;
                        StringBuilder signature=new StringBuilder();
                        for(var row:readings){
                            ScanStore.addReviewedName(row.name(),row.alternatives(),row.thumbnail());
                            signature.append(LeaderboardParser.key(row.name())).append("\n");
                        }
                        completeFrame(readings.size(),signature.toString());
                    });
            }else{
                task=recognizer.process(InputImage.fromBitmap(ocrFrame,0)).addOnSuccessListener(result->{
                    if(!running)return;
                    var readings=LeaderboardParser.extract(NameScan.words(result),captured.getWidth(),captured.getHeight(),false);
                    for(var row:readings)ScanStore.add(row.name(),row.points());
                    completeFrame(readings.size(),result.getText().replaceAll("\\s+"," ").trim());
                });
            }
            task.addOnFailureListener(error->{if(running)ScanStore.status="Errore lettura: "+error.getMessage();})
                .addOnCompleteListener(done->{if(ocrFrame!=captured)ocrFrame.recycle();captured.recycle();busy=false;});
        }catch(Exception e){
            if(recognition!=null && recognition!=frame && !recognition.isRecycled())recognition.recycle();
            if(frame!=null && !frame.isRecycled())frame.recycle();
            busy=false;ScanStore.status="Errore cattura: "+e.getMessage();
        }
    }
    private void completeFrame(int readings,String signature){
        ScanStore.frames++;
        ScanStore.status=BotAccessibilityService.outcome.isEmpty()?
            "Letture: "+ScanStore.frames+" · Nomi: "+ScanStore.readings().size()+" · completezza da verificare":BotAccessibilityService.outcome;
        persist(this);BotAccessibilityService.onFrame(signature,readings);
    }
    public static JSONArray reviewJson() throws JSONException {
        JSONArray reviews=new JSONArray();
        for(var review:ScanStore.nameReviews())reviews.put(new JSONObject().put("name",review.name())
            .put("alternatives",new JSONArray(review.alternatives())).put("thumbnail",review.thumbnail()));
        return reviews;
    }
    public static void persist(Context context){
        try{
            JSONArray rows=new JSONArray();
            for(var e:ScanStore.readings())rows.put(new JSONObject().put("name",e.name()).put("points",e.points()==null?JSONObject.NULL:e.points()));
            context.getSharedPreferences("legx-scans",MODE_PRIVATE).edit().putString("rows",rows.toString())
                .putBoolean("namesOnly",ScanStore.namesOnly).putInt("frames",ScanStore.frames).putString("reviews",reviewJson().toString()).apply();
        }catch(JSONException ignored){}
    }
    public static void restore(Context context){
        if(running || !ScanStore.readings().isEmpty())return;
        var preferences=context.getSharedPreferences("legx-scans",MODE_PRIVATE);
        try{
            JSONArray rows=new JSONArray(preferences.getString("rows","[]"));
            List<ScanStore.Entry> saved=new ArrayList<>();
            for(int i=0;i<rows.length();i++){
                JSONObject row=rows.getJSONObject(i);
                saved.add(new ScanStore.Entry(row.getString("name"),row.isNull("points")?null:row.getLong("points"),1,false));
            }
            if(!saved.isEmpty()){
                ScanStore.restore(saved,preferences.getBoolean("namesOnly",false),preferences.getInt("frames",0));
                JSONArray reviews=new JSONArray(preferences.getString("reviews","[]"));
                for(int i=0;i<reviews.length();i++){
                    JSONObject review=reviews.getJSONObject(i);List<String> alternatives=new ArrayList<>();
                    JSONArray options=review.optJSONArray("alternatives");
                    if(options!=null)for(int j=0;j<options.length();j++)alternatives.add(options.getString(j));
                    ScanStore.restoreReview(review.getString("name"),alternatives,review.optString("thumbnail",""));
                }
            }
        }catch(JSONException ignored){}
    }
    @Override public void onDestroy(){
        running=false;BotAccessibilityService.stop();
        if(reader!=null)reader.setOnImageAvailableListener(null,null);
        if(display!=null)display.release();
        if(reader!=null)reader.close();
        if(projection!=null){projection.unregisterCallback(callback);projection.stop();}
        ocrExecutor.shutdown();
        if(recognizer!=null)recognizer.close();
        persist(this);
        ScanStore.status="Scansione ferma · verifica i nomi prima di aggiornare la rosa";
        stopForeground(STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
