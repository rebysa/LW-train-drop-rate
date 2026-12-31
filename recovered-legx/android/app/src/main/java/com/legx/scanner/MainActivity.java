package com.legx.scanner;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.media.projection.MediaProjectionManager;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.View;
import android.webkit.*;
import android.widget.*;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import org.json.*;

public class MainActivity extends Activity {
    public static volatile boolean visible;
    private static final int CAPTURE=41, FILES=42;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private TextView status;
    private Switch automatic;
    private Button rosterTab, drawTab, scanButton, reviewButton;
    private TextView guide;
    private boolean rosterMode=true;
    private final int background=Color.rgb(9,14,26), panelColor=Color.rgb(16,26,44),
        accent=Color.rgb(56,189,248), muted=Color.rgb(156,174,197);
    private WebView web;
    private boolean ready, requestedNames, requestedAuto;
    private ValueCallback<Uri[]> fileCallback;
    private final Runnable refresh=new Runnable(){
        @Override public void run(){
            updateControls();
            if(!ready && web!=null)web.evaluateJavascript("typeof window.legxReceiveRosterScan === 'function' && typeof window.legxReceiveScan === 'function'",value->{ready="true".equals(value);if(ready)applyWebMode();});
            handler.postDelayed(this,1000);
        }
    };
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private GradientDrawable surface(int color,int stroke,int radius){
        GradientDrawable shape=new GradientDrawable();shape.setColor(color);
        shape.setCornerRadius(dp(radius));if(stroke!=0)shape.setStroke(dp(1),stroke);return shape;
    }
    private void styleButton(Button button,boolean filled){
        button.setTextColor(filled?background:Color.rgb(223,234,247));
        button.setBackground(new RippleDrawable(ColorStateList.valueOf(Color.argb(65,255,255,255)),
            surface(filled?accent:panelColor,filled?0:Color.rgb(40,61,86),14),null));
    }
    private Button button(String text,Runnable action){
        Button button=new Button(this);button.setText(text);button.setAllCaps(false);button.setTextSize(14);
        button.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        button.setGravity(Gravity.CENTER);button.setMinHeight(0);button.setMinimumHeight(0);
        button.setPadding(dp(8),0,dp(8),0);button.setElevation(0);button.setStateListAnimator(null);
        styleButton(button,false);button.setOnClickListener(v->action.run());return button;
    }
    private void row(LinearLayout parent,int height,Button first,Button second){
        LinearLayout row=new LinearLayout(this);
        row.addView(first,new LinearLayout.LayoutParams(0,dp(height),1));
        row.addView(new View(this),new LinearLayout.LayoutParams(dp(8),1));
        row.addView(second,new LinearLayout.LayoutParams(0,dp(height),1));parent.addView(row);
    }
    private void selectMode(boolean rosa){
        rosterMode=rosa;styleButton(rosterTab,rosa);styleButton(drawTab,!rosa);
        updateControls();applyWebMode();if(web!=null)web.scrollTo(0,0);
    }
    private void applyWebMode(){
        if(web!=null && ready)web.evaluateJavascript("document.body.dataset.mode='"+(rosterMode?"roster":"draw")+"'",null);
    }
    private void updateControls(){
        int count=ScanStore.readings().size();boolean running=ScanService.running;
        scanButton.setText(running?"Scansione in corso":rosterMode?"Scansiona nomi":"Scansiona nomi e punti");
        scanButton.setEnabled(!running && !ScanService.busy);scanButton.setAlpha(scanButton.isEnabled()?1f:0.5f);
        reviewButton.setText(running?"Ferma e verifica":rosterMode?"Verifica nomi":"Mostra partecipanti");
        boolean hasScores=ScanStore.readings().stream().anyMatch(e->e.points()!=null);
        reviewButton.setEnabled(running || (count>0 && (rosterMode || hasScores)));
        reviewButton.setAlpha(reviewButton.isEnabled()?1f:0.4f);
        rosterTab.setEnabled(!running);drawTab.setEnabled(!running);automatic.setEnabled(!running);
        if(running)status.setText("Scansione in corso · "+count+" nomi letti");
        else if(count>0)status.setText(count+" nomi acquisiti · pronti da verificare");
        else status.setText("Nessuna scansione acquisita");
        if(ScanStore.status.startsWith("Errore") || ScanStore.status.startsWith("Avvio") || ScanStore.status.startsWith("Scorrimento"))
            status.setText(ScanStore.status+" · "+count+" nomi");
        String first=rosterMode?"1  Tocca Scansiona nomi.":"1  Tocca Scansiona nomi e punti.";
        String screen=rosterMode?"Classifica della forza → Potenza":"la classifica dell’alleanza";
        String second="2  Apri "+screen+" in Last War"+(automatic.isChecked()?", dall’inizio.":" e scorri lentamente.");
        guide.setText(first+"\n"+second+"\n3  Torna qui e tocca Ferma e verifica.");
    }
    @Override public void onCreate(Bundle state){
        super.onCreate(state);ScanService.restore(this);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(9,14,26));
        root.setFitsSystemWindows(true);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(16),dp(10),dp(16),dp(12));
        LinearLayout brand=new LinearLayout(this);brand.setGravity(Gravity.CENTER_VERTICAL);brand.setPadding(0,0,0,dp(10));
        ImageView logo=new ImageView(this);logo.setImageResource(R.mipmap.ic_launcher);logo.setContentDescription("Logo legX");
        brand.addView(logo,new LinearLayout.LayoutParams(dp(42),dp(42)));
        TextView title=new TextView(this);title.setText("legX");title.setTextColor(Color.WHITE);title.setTextSize(23);
        title.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));title.setPadding(dp(10),0,0,0);
        brand.addView(title);panel.addView(brand);
        rosterTab=button("Rosa",()->selectMode(true));drawTab=button("Estrazione",()->selectMode(false));
        row(panel,42,rosterTab,drawTab);styleButton(rosterTab,true);
        guide=new TextView(this);guide.setTextColor(Color.rgb(203,216,233));guide.setTextSize(12);
        guide.setLineSpacing(dp(2),1f);guide.setPadding(0,dp(10),0,dp(4));panel.addView(guide);
        automatic=new Switch(this);automatic.setText("Scorrimento automatico");automatic.setTextSize(13);
        automatic.setThumbTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{accent,muted}));
        automatic.setTrackTintList(new ColorStateList(new int[][]{new int[]{android.R.attr.state_checked},new int[]{}},new int[]{Color.rgb(24,72,98),Color.rgb(40,52,68)}));
        automatic.setTextColor(muted);automatic.setChecked(state==null || state.getBoolean("automatic",true));automatic.setPadding(0,0,0,dp(4));
        automatic.setMinHeight(dp(40));automatic.setOnCheckedChangeListener((b,checked)->{if(scanButton!=null)updateControls();});panel.addView(automatic);
        scanButton=button("Scansiona nomi",this::startScan);styleButton(scanButton,true);
        reviewButton=button("Verifica nomi",()->importWhenStopped(rosterMode,0));
        row(panel,52,scanButton,reviewButton);
        status=new TextView(this);status.setTextColor(muted);status.setTextSize(11);
        status.setPadding(0,dp(7),0,0);status.setMaxLines(2);panel.addView(status);
        root.addView(panel);
        if(state!=null){rosterMode=state.getBoolean("rosterMode",true);requestedNames=state.getBoolean("requestedNames",true);requestedAuto=state.getBoolean("requestedAuto",true);}
        if(ScanService.running)rosterMode=ScanStore.namesOnly;
        styleButton(rosterTab,rosterMode);styleButton(drawTab,!rosterMode);updateControls();
        web=new WebView(this);web.setBackgroundColor(Color.rgb(9,14,26));
        web.getSettings().setJavaScriptEnabled(true);web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);web.getSettings().setAllowContentAccess(true);
        web.setWebViewClient(new WebViewClient(){
            @Override public void onPageFinished(WebView view,String url){ready=true;applyWebMode();}
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){
                return !"appassets.androidplatform.net".equals(request.getUrl().getHost());
            }
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> callback,FileChooserParams params){
                if(fileCallback!=null)fileCallback.onReceiveValue(null);
                fileCallback=callback;
                Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE)
                    .putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
                startActivityForResult(pick,FILES);return true;
            }
        });
        root.addView(web,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
        if(Build.VERSION.SDK_INT>=30){
            root.setOnApplyWindowInsetsListener((view,insets)->{
                var bars=insets.getInsets(android.view.WindowInsets.Type.systemBars()|android.view.WindowInsets.Type.displayCutout());
                view.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;
            });root.requestApplyInsets();
        }
        try(var stream=getAssets().open("ocr.html")){
            String html=readHtml(stream).replace("<body>","<body class=\"native-scanner\" data-mode=\""+(rosterMode?"roster":"draw")+"\">")
                .replace("</head>","<style>body.native-scanner #dropZone,body.native-scanner #readBtn{display:none!important}</style></head>");
            web.loadDataWithBaseURL("https://appassets.androidplatform.net/",html,"text/html","UTF-8",null);
        }catch(Exception e){status.setText("Impossibile caricare la pagina: "+e.getMessage());}
        if(Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=android.content.pm.PackageManager.PERMISSION_GRANTED)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},43);
    }
    private static String readHtml(java.io.InputStream stream) throws java.io.IOException {
        java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
        byte[] buffer=new byte[8192];int count;
        while((count=stream.read(buffer))!=-1)out.write(buffer,0,count);
        return out.toString(StandardCharsets.UTF_8.name());
    }
    private void startScan(){
        if(ScanService.running || ScanService.busy){Toast.makeText(this,"Ferma la scansione in corso prima di iniziarne un’altra",Toast.LENGTH_LONG).show();return;}
        if(automatic.isChecked() && !BotAccessibilityService.available()){
            new AlertDialog.Builder(this).setTitle("Attiva lo scorrimento automatico")
                .setMessage("Nelle impostazioni apri App installate (o Servizi scaricati), scegli legX Scorrimento e attivalo. Poi torna qui e tocca di nuovo Scansiona. Puoi anche disattivare Scorrimento automatico e scorrere tu la classifica.")
                .setPositiveButton("Apri impostazioni",(d,w)->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNegativeButton("Annulla",null).show();return;
        }
        new AlertDialog.Builder(this).setTitle(rosterMode?"Scansiona i nomi della rosa":"Scansiona i partecipanti")
            .setMessage("1. Autorizza la condivisione dello schermo.\n\n2. "+(rosterMode?"Apri Last War → Classifica della forza → Potenza, partendo dalla prima riga.":"Apri Last War e mostra la classifica con i membri della tua alleanza, partendo dall’inizio.")+"\n\n3. Torna in legX e tocca Ferma e verifica.\n\n"+(rosterMode?"Leggerò solo i nomi, senza usare il range punti. Potrai verificare chi aggiungere e chi rimuovere prima di salvare la rosa.":"Leggerò nomi e punti. Il range sceglierà chi partecipa al sorteggio."))
            .setPositiveButton("Avvia",(d,w)->{
                requestedNames=rosterMode;requestedAuto=automatic.isChecked();
                MediaProjectionManager manager=getSystemService(MediaProjectionManager.class);
                Intent captureIntent=Build.VERSION.SDK_INT>=34?
                    manager.createScreenCaptureIntent(android.media.projection.MediaProjectionConfig.createConfigForDefaultDisplay()):manager.createScreenCaptureIntent();
                startActivityForResult(captureIntent,CAPTURE);
            }).setNegativeButton("Annulla",null).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==FILES && fileCallback!=null){
            ArrayList<Uri> uris=new ArrayList<>();
            if(result==RESULT_OK && data!=null){
                if(data.getClipData()!=null)for(int i=0;i<data.getClipData().getItemCount();i++)uris.add(data.getClipData().getItemAt(i).getUri());
                else if(data.getData()!=null)uris.add(data.getData());
            }
            fileCallback.onReceiveValue(uris.isEmpty()?null:uris.toArray(new Uri[0]));fileCallback=null;
        }
        if(request==CAPTURE && result==RESULT_OK && data!=null){
            startForegroundService(new Intent(this,ScanService.class).setAction(ScanService.START)
                .putExtra("resultCode",result).putExtra("resultData",data)
                .putExtra("namesOnly",requestedNames).putExtra("autoScroll",requestedAuto));
            Toast.makeText(this,"Apri ora la classifica di Last War dall’inizio",Toast.LENGTH_LONG).show();
        }
    }
    private void importWhenStopped(boolean roster,int attempts){
        if(!ready){Toast.makeText(this,"Attendi il caricamento della pagina",Toast.LENGTH_SHORT).show();return;}
        if(attempts==0){BotAccessibilityService.stop();stopService(new Intent(this,ScanService.class));}
        if(ScanService.running || ScanService.busy){
            if(attempts>=50){Toast.makeText(this,"La lettura sta terminando: riprova fra poco",Toast.LENGTH_LONG).show();return;}
            handler.postDelayed(()->importWhenStopped(roster,attempts+1),100);return;
        }
        try{
            JSONArray rows=new JSONArray();
            for(var entry:ScanStore.readings()){
                if(roster)rows.put(entry.name());
                else if(entry.points()!=null)rows.put(new JSONObject().put("name",entry.name()).put("points",entry.points()));
            }
            if(rows.length()==0){Toast.makeText(this,roster?"Nessun nome letto: esegui una scansione":"Per estrarre, apri Estrazione e tocca Scansiona nomi e punti",Toast.LENGTH_LONG).show();return;}
            JSONObject payload=new JSONObject().put("schema",roster?"legx-roster-scan-v1":"legx-scanner-v1")
                .put(roster?"names":"players",rows);
            if(roster)payload.put("reviews",ScanService.reviewJson());
            String script="window."+(roster?"legxReceiveRosterScan":"legxReceiveScan")+"("+JSONObject.quote(payload.toString())+")";
            web.evaluateJavascript(script,value->{
                if(!"true".equals(value))Toast.makeText(this,"Importazione non riuscita: controlla il messaggio nella pagina",Toast.LENGTH_LONG).show();
            });
        }catch(JSONException e){Toast.makeText(this,"Importazione non riuscita",Toast.LENGTH_LONG).show();}
    }
    @Override protected void onSaveInstanceState(Bundle out){
        out.putBoolean("automatic",automatic.isChecked());out.putBoolean("rosterMode",rosterMode);out.putBoolean("requestedNames",requestedNames);out.putBoolean("requestedAuto",requestedAuto);
        super.onSaveInstanceState(out);
    }
    @Override protected void onStart(){super.onStart();visible=true;handler.post(refresh);}
    @Override protected void onStop(){visible=false;handler.removeCallbacks(refresh);super.onStop();}
    @Override protected void onDestroy(){
        handler.removeCallbacksAndMessages(null);
        if(fileCallback!=null)fileCallback.onReceiveValue(null);
        web.destroy();super.onDestroy();
    }
}
