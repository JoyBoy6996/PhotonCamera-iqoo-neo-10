package io.joyboy.neo10cameralab;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.hardware.camera2.CameraManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;
import android.text.InputType;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.zip.*;

public final class MainActivity extends Activity {
    private static final int EXPORT = 41, PERMISSION = 42, EXPORT_REPORT = 43;
    private HandlerThread thread;
    private Handler worker;
    private CameraLab lab;
    private File output, report;
    private TextView status, logView;
    private Button scan, capture, cancel, export, exportReport, clear;
    private EditText cameraId, physicalId, vendorValue, zoom;
    private Spinner format, mode, vendor;
    private CheckBox experimental;
    private boolean busy, destroyed;
    private final Handler ui = new Handler(Looper.getMainLooper());

    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        output=new File(getFilesDir(),"lab-results");
        if(!output.exists()&&!output.mkdirs()){
            Toast.makeText(this,"Cannot create local results directory",Toast.LENGTH_LONG).show();
            finish();return;
        }
        report=new File(output,"report.txt");
        thread=new HandlerThread("CameraLab");thread.start();worker=new Handler(thread.getLooper());
        lab=new CameraLab(getSystemService(CameraManager.class),worker,output,this::record);
        ScrollView scroll=new ScrollView(this);
        LinearLayout page=new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20),dp(20),dp(20),dp(24));
        page.setBackgroundColor(Color.rgb(15,18,23));
        scroll.addView(page);setContentView(scroll);
        scroll.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
            v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
            return insets;
        });
        text(page,R.string.app_name,26);
        text(page,R.string.subtitle,14);
        text(page,R.string.warning,14);
        scan=button(page,R.string.scan,()->{
            if(!permission())return;
            setBusy(true,false);
            worker.post(()->{try{lab.scan();}finally{complete();}});
        });
        cameraId=input(page,R.string.camera_id,"0",InputType.TYPE_CLASS_TEXT);
        physicalId=input(page,R.string.physical_id,"",InputType.TYPE_CLASS_TEXT);
        text(page,R.string.format,14);format=spinner(page,CameraLab.FORMATS_NAMES);
        text(page,R.string.pixel_mode,14);mode=spinner(page,new String[]{getString(R.string.standard),getString(R.string.maximum)});
        experimental=new CheckBox(this);experimental.setText(R.string.experimental_resolution);page.addView(experimental);
        text(page,R.string.vendor,14);
        vendor=spinner(page,new String[]{getString(R.string.none),CameraLab.VENDOR[1],CameraLab.VENDOR[2]});
        vendorValue=input(page,R.string.vendor_value,"",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_SIGNED);
        zoom=input(page,R.string.zoom,"",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        capture=button(page,R.string.capture,this::capture);
        cancel=button(page,R.string.cancel,()->worker.post(lab::cancel));cancel.setEnabled(false);
        export=button(page,R.string.export,()->chooseExport(false));
        exportReport=button(page,R.string.export_report,()->chooseExport(true));
        clear=button(page,R.string.clear,()->new AlertDialog.Builder(this).setMessage(R.string.clear_confirm)
            .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok,(d,w)->{
                setBusy(true,false);
                worker.post(()->{try{
                    File[] files=output.listFiles();if(files!=null)for(File f:files)if(f.isFile()&&!f.delete())record("Could not remove "+f.getName());
                    ui.post(()->{if(!destroyed)logView.setText("");});
                }finally{complete();}});
            }).show());
        status=text(page,R.string.idle,15);
        logView=new TextView(this);logView.setTextSize(12);logView.setTextIsSelectable(true);
        logView.setTypeface(android.graphics.Typeface.MONOSPACE);page.addView(logView);
        worker.post(()->{
            if(report.exists()){
                try(RandomAccessFile in=new RandomAccessFile(report,"r")){
                    long len=in.length();int count=(int)Math.min(len,16000L);in.seek(len-count);
                    byte[] b=new byte[count];in.readFully(b);
                    String old=new String(b,StandardCharsets.UTF_8);
                    ui.post(()->{if(!destroyed)logView.setText(old);});
                }catch(IOException e){record("Cannot read previous report: "+e);}
            }
        });
    }

    private void capture(){
        if(!permission())return;
        try {
            String id=cameraId.getText().toString().trim(), physical=physicalId.getText().toString().trim();
            if(!id.matches("[0-9]{1,4}")||(!physical.isEmpty()&&!physical.matches("[0-9]{1,4}")))
                throw new IllegalArgumentException("Enter numeric camera IDs");
            String key=CameraLab.VENDOR[vendor.getSelectedItemPosition()];
            String value=vendorValue.getText().toString().trim(), ratio=zoom.getText().toString().trim();
            Integer v=key.isEmpty()?null:Integer.valueOf(value);
            Float z=ratio.isEmpty()?null:Float.valueOf(ratio);
            if(z!=null&&(!Float.isFinite(z)||z<=0))throw new IllegalArgumentException("Invalid zoom");
            if(key.equals(CameraLab.VENDOR[2])&&(v==null||(v!=0&&v!=1)))
                throw new IllegalArgumentException("In-sensor zoom value must be 0 or 1");
            if(key.equals(CameraLab.VENDOR[1])&&(v==null||v<0||v>12))
                throw new IllegalArgumentException("Sensor mode test index must be between 0 and 12");
            CameraLab.Options options=new CameraLab.Options(id,physical,CameraLab.FORMATS[format.getSelectedItemPosition()],
                mode.getSelectedItemPosition()==1,experimental.isChecked(),key,v,z);
            setBusy(true,true);worker.post(()->lab.start(options,this::complete));
        }catch(Exception e){Toast.makeText(this,String.valueOf(e.getMessage()),Toast.LENGTH_LONG).show();}
    }
    private boolean permission(){
        if(checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)return true;
        requestPermissions(new String[]{Manifest.permission.CAMERA},PERMISSION);
        Toast.makeText(this,R.string.permission,Toast.LENGTH_LONG).show();return false;
    }
    private void setBusy(boolean value,boolean canCancel){
        busy=value;
        scan.setEnabled(!value);capture.setEnabled(!value);export.setEnabled(!value);exportReport.setEnabled(!value);clear.setEnabled(!value);
        cancel.setEnabled(value&&canCancel);
        status.setText(value?R.string.busy:R.string.idle);
    }
    private void complete(){ui.post(()->{if(!destroyed)setBusy(false,false);});}
    private void record(String message){
        String line=message+"\n";
        boolean saved=true;
        try(FileOutputStream out=new FileOutputStream(report,true)){out.write(line.getBytes(StandardCharsets.UTF_8));}
        catch(IOException e){saved=false;}
        final String displayed=saved?line:line+"[Report write failed]\n";
        ui.post(()->{
            if(destroyed)return;
            String previous=logView.getText().toString();
            String next=previous+displayed;
            logView.setText(next.length()>16000?next.substring(next.length()-16000):next);
        });
    }
    private void chooseExport(boolean reportOnly){
        Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(reportOnly?"text/plain":"application/zip");
        i.putExtra(Intent.EXTRA_TITLE,"Neo10-Camera-Lab-"+System.currentTimeMillis()+(reportOnly?".txt":".zip"));
        try{startActivityForResult(i,reportOnly?EXPORT_REPORT:EXPORT);}catch(Exception e){Toast.makeText(this,e.toString(),Toast.LENGTH_LONG).show();}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if((request!=EXPORT&&request!=EXPORT_REPORT)||result!=RESULT_OK||data==null||data.getData()==null)return;
        if(busy)return;
        android.net.Uri uri=data.getData();setBusy(true,false);
        worker.post(()->{
            try(OutputStream dest=getContentResolver().openOutputStream(uri)){
                if(dest==null)throw new IOException("Cannot open destination");
                if(request==EXPORT_REPORT){
                    try(InputStream in=new FileInputStream(report)){
                        byte[] chunk=new byte[65536];int n;
                        while((n=in.read(chunk))!=-1)dest.write(chunk,0,n);
                    }
                    dest.flush();
                }else try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(dest))){
                    File[] files=output.listFiles();byte[] chunk=new byte[65536];
                    if(files!=null)for(File f:files){
                        if(!f.isFile())continue;
                        zip.putNextEntry(new ZipEntry(f.getName()));
                        try(InputStream in=new FileInputStream(f)){
                            int n;while((n=in.read(chunk))!=-1)zip.write(chunk,0,n);
                        }
                        zip.closeEntry();
                    }
                }
                record("Export completed");
            }catch(Exception e){record("Export failed: "+e);}
            finally{complete();}
        });
    }
    @Override protected void onStop(){
        if(worker!=null)worker.post(lab::cancel);
        super.onStop();
    }
    @Override protected void onDestroy(){
        destroyed=true;
        if(worker!=null){worker.post(lab::cancel);thread.quitSafely();}
        super.onDestroy();
    }
    private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private TextView text(LinearLayout page,int label,int size){
        TextView t=new TextView(this);t.setText(label);t.setTextSize(size);t.setPadding(0,dp(8),0,dp(5));page.addView(t);return t;
    }
    private EditText input(LinearLayout page,int label,String value,int type){
        text(page,label,14);EditText e=new EditText(this);e.setSingleLine();e.setInputType(type);e.setText(value);page.addView(e);return e;
    }
    private Spinner spinner(LinearLayout page,String[] entries){
        Spinner s=new Spinner(this);
        ArrayAdapter<String>a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,entries);
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);page.addView(s);return s;
    }
    private Button button(LinearLayout page,int label,Runnable action){
        Button b=new Button(this);b.setText(label);b.setAllCaps(false);b.setOnClickListener(v->action.run());page.addView(b);return b;
    }
}
