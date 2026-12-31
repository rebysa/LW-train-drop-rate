package com.legx.scanner;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

/** Scroll only after OCR completes and the current frame has settled. */
public class BotAccessibilityService extends AccessibilityService {
    private static BotAccessibilityService instance;
    private static boolean active, gesture;
    private static long settleUntil;
    public static String outcome="";
    private String previousFrame="", previousPage="";
    private int stable, unchangedPages, swipes;
    public static boolean available() {return instance!=null;}
    public static boolean moving() {return gesture || SystemClock.elapsedRealtime()<settleUntil;}
    public static void configure(boolean enabled) {
        stop();active=enabled;outcome="";
        if(instance!=null){instance.previousFrame="";instance.previousPage="";instance.stable=0;instance.unchangedPages=0;instance.swipes=0;}
        settleUntil=SystemClock.elapsedRealtime()+1500;
    }
    public static void stop() {active=false;}
    public static void onFrame(String signature, int readings) {
        if(!active || instance==null || moving() || readings==0)return;
        instance.frame(signature);
    }
    private void frame(String signature) {
        AccessibilityNodeInfo root=getRootInActiveWindow();
        if(root==null)return;
        String pkg=String.valueOf(root.getPackageName());
        root.recycle();
        if(pkg.equals(getPackageName()) || pkg.equals("com.android.systemui") || pkg.contains("launcher"))return;
        stable=signature.equals(previousFrame)?stable+1:1;
        previousFrame=signature;
        if(stable<2)return;
        if(signature.equals(previousPage))unchangedPages++;else unchangedPages=0;
        if(unchangedPages>=3 || swipes>=120) {
            active=false;
            outcome="Scorrimento fermato · completezza da verificare · controlla i nomi";
            ScanStore.status=outcome;
            return;
        }
        previousPage=signature;stable=0;
        var metrics=getResources().getDisplayMetrics();
        Path path=new Path();
        path.moveTo(metrics.widthPixels*0.5f,metrics.heightPixels*0.65f);
        path.lineTo(metrics.widthPixels*0.5f,metrics.heightPixels*0.43f);
        gesture=true;
        GestureDescription description=new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(path,0,750)).build();
        boolean sent=dispatchGesture(description,new GestureResultCallback(){
            @Override public void onCompleted(GestureDescription ignored){
                gesture=false;settleUntil=SystemClock.elapsedRealtime()+1200;
            }
            @Override public void onCancelled(GestureDescription ignored){
                gesture=false;active=false;outcome="Scorrimento interrotto · verifica la scansione";ScanStore.status=outcome;
            }
        },null);
        if(sent)swipes++;
        else {gesture=false;active=false;outcome="Scorrimento non riuscito · verifica Accessibilità";ScanStore.status=outcome;}
    }
    @Override protected void onServiceConnected(){super.onServiceConnected();instance=this;}
    @Override public void onAccessibilityEvent(AccessibilityEvent event){}
    @Override public void onInterrupt(){stop();}
    @Override public void onDestroy(){if(instance==this)instance=null;stop();super.onDestroy();}
}
