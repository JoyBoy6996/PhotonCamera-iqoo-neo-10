package io.joyboy.neo10cameralab;

import android.annotation.SuppressLint;
import android.graphics.ImageFormat;
import android.graphics.BitmapFactory;
import android.hardware.camera2.*;
import android.hardware.camera2.params.*;
import android.media.Image;
import android.media.ImageReader;
import android.os.Build;
import android.os.Handler;
import android.util.Size;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.*;
import java.util.function.Consumer;

final class CameraLab {
    static final int[] FORMATS = {ImageFormat.JPEG, ImageFormat.RAW_SENSOR, ImageFormat.RAW10, ImageFormat.RAW12, ImageFormat.YUV_420_888};
    static final String[] FORMATS_NAMES = {"JPEG", "RAW_SENSOR (DNG)", "RAW10", "RAW12", "YUV_420_888"};
    static final String[] VENDOR = {"", "vivo.control.forceSensorMode", "org.codeaurora.qcamera3.sessionParameters.EnableInsensorZoom"};
    final CameraManager manager;
    final Handler worker;
    final File directory;
    final Consumer<String> log;
    private Run active;

    CameraLab(CameraManager manager, Handler worker, File directory, Consumer<String> log) {
        this.manager = manager; this.worker = worker; this.directory = directory; this.log = log;
    }

    void scan() {
        log.accept("=== SCAN " + new Date() + " ===");
        log.accept("Package: io.joyboy.neo10cameralab; " + Build.MANUFACTURER + " " + Build.MODEL
                + "; SDK=" + Build.VERSION.SDK_INT + "; fingerprint=" + Build.FINGERPRINT);
        try {
            Set<String> ids = new LinkedHashSet<>(Arrays.asList(manager.getCameraIdList()));
            log.accept("CameraManager.getCameraIdList(): " + ids);
            ids.addAll(Arrays.asList("0", "1", "2", "3"));
            for (String id : ids) {
                try {
                    CameraCharacteristics c = manager.getCameraCharacteristics(id);
                    log.accept("--- Camera " + id + " ---");
                    log.accept("physical IDs: " + c.getPhysicalCameraIds());
                    detail(c, CameraCharacteristics.LENS_FACING);
                    detail(c, CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS);
                    detail(c, CameraCharacteristics.LENS_INFO_AVAILABLE_APERTURES);
                    detail(c, CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION);
                    detail(c, CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL);
                    detail(c, CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
                    detail(c, CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE);
                    detail(c, CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
                    detail(c, CameraCharacteristics.SENSOR_INFO_PHYSICAL_SIZE);
                    detail(c, CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT);
                    detail(c, CameraCharacteristics.SENSOR_INFO_WHITE_LEVEL);
                    detail(c, CameraCharacteristics.SENSOR_BLACK_LEVEL_PATTERN);
                    detail(c, CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);
                    detail(c, CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
                    detail(c, CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
                    if (Build.VERSION.SDK_INT >= 31) {
                        detail(c, CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE_MAXIMUM_RESOLUTION);
                        detail(c, CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE_MAXIMUM_RESOLUTION);
                        detail(c, CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE);
                    }
                    maps(c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP), "standard");
                    if (Build.VERSION.SDK_INT >= 31)
                        maps(c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION), "maximum");
                    log.accept("Characteristic keys: " + names(c.getKeys()));
                    log.accept("Request keys: " + names(c.getAvailableCaptureRequestKeys()));
                    log.accept("Session keys: " + names(c.getAvailableSessionKeys()));
                    log.accept("Result keys: " + names(c.getAvailableCaptureResultKeys()));
                    log.accept("Physical request keys: " + names(c.getAvailablePhysicalCameraRequestKeys()));
                } catch (Exception e) { log.accept("Camera " + id + " characteristics unavailable: " + e); }
            }
        } catch (Exception e) { log.accept("Scan failed: " + e); }
        log.accept("=== SCAN COMPLETE ===");
    }

    private <T> void detail(CameraCharacteristics c, CameraCharacteristics.Key<T> k) {
        log.accept(k.getName() + " = " + printable(c.get(k)));
    }
    private static String printable(Object o) {
        if (o == null) return "unavailable";
        if (o.getClass().isArray()) {
            int n = java.lang.reflect.Array.getLength(o);
            List<String> parts = new ArrayList<>();
            for (int i=0; i<n; i++) parts.add(printable(java.lang.reflect.Array.get(o,i)));
            return parts.toString();
        }
        return String.valueOf(o);
    }
    private static String names(List<?> keys) {
        if (keys == null) return "unavailable";
        List<String> names = new ArrayList<>();
        for (Object k : keys) {
            if (k instanceof CameraCharacteristics.Key) names.add(((CameraCharacteristics.Key<?>)k).getName());
            else if (k instanceof CaptureRequest.Key) names.add(((CaptureRequest.Key<?>)k).getName());
            else if (k instanceof CaptureResult.Key) names.add(((CaptureResult.Key<?>)k).getName());
        }
        Collections.sort(names);
        return names.toString();
    }
    private void maps(StreamConfigurationMap map, String label) {
        if (map == null) { log.accept(label + " stream map unavailable"); return; }
        for (int format : FORMATS) {
            Size[] sizes = map.getOutputSizes(format);
            log.accept(label + " format " + format + " = " + Arrays.toString(sizes));
        }
        log.accept(label + " high-speed video sizes: " + Arrays.toString(map.getHighSpeedVideoSizes()));
        for (Size s : map.getHighSpeedVideoSizes())
            log.accept("HFR " + s + ": " + Arrays.toString(map.getHighSpeedVideoFpsRangesFor(s)));
    }

    static final class Options {
        final String id, physical, vendor;
        final int format;
        final boolean max, experimental;
        final Integer value;
        final Float zoom;
        Options(String id, String physical, int format, boolean max, boolean experimental, String vendor, Integer value, Float zoom) {
            this.id=id; this.physical=physical; this.format=format; this.max=max; this.experimental=experimental;
            this.vendor=vendor; this.value=value; this.zoom=zoom;
        }
    }

    @SuppressLint("MissingPermission")
    void start(Options opt, Runnable finished) {
        if (active != null) { log.accept("Capture already active"); finished.run(); return; }
        Run r = new Run(opt, finished);
        active = r;
        r.log("=== CAPTURE " + new Date() + " ===");
        try {
            if (directory.getUsableSpace() < 250L * 1024 * 1024) throw new IOException("At least 250 MiB free space required");
            if (directorySize() > 600L * 1024 * 1024) throw new IOException("Export and clear results before further captures");
            r.parent = manager.getCameraCharacteristics(opt.id);
            if (!opt.physical.isEmpty() && !r.parent.getPhysicalCameraIds().contains(opt.physical))
                throw new IllegalArgumentException("Physical ID not advertised for selected logical camera");
            r.sensor = opt.physical.isEmpty() ? r.parent : manager.getCameraCharacteristics(opt.physical);
            if (opt.max && Build.VERSION.SDK_INT < 31) throw new IllegalArgumentException("Maximum pixel mode requires API 31");
            StreamConfigurationMap map = opt.max
                ? r.sensor.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP_MAXIMUM_RESOLUTION)
                : r.sensor.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            Size[] sizes = map == null ? null : map.getOutputSizes(opt.format);
            if (sizes != null && sizes.length != 0) {
                r.size = Collections.max(Arrays.asList(sizes), Comparator.comparingLong(x -> (long)x.getWidth()*x.getHeight()));
            }
            if (opt.experimental) {
                if (Build.VERSION.SDK_INT < 31) throw new IllegalArgumentException("Needs API 31");
                Size full = r.sensor.get(CameraCharacteristics.SENSOR_INFO_PIXEL_ARRAY_SIZE_MAXIMUM_RESOLUTION);
                if (full == null) throw new IllegalArgumentException("No maximum sensor dimensions advertised");
                if (!Build.MANUFACTURER.equalsIgnoreCase("vivo") || !Build.MODEL.equalsIgnoreCase("I2405"))
                    throw new IllegalArgumentException("Unadvertised output test restricted to Vivo I2405");
                r.size = full;
            }
            if (r.size == null) throw new IllegalArgumentException("Selected format/resolution not advertised");
            if ((long)r.size.getWidth()*r.size.getHeight() > 55_000_000L) throw new IllegalArgumentException("Resolution exceeds lab limit");
            r.log("open ID=" + opt.id + " physical=" + opt.physical + " format=" + opt.format + " size=" + r.size
                + " pixelMode=" + (opt.max?"MAX":"DEFAULT") + " experimental=" + opt.experimental
                + " vendor=" + opt.vendor + " value=" + opt.value + " zoom=" + opt.zoom);
            r.reader = ImageReader.newInstance(r.size.getWidth(), r.size.getHeight(), opt.format, 2);
            r.reader.setOnImageAvailableListener(reader -> {
                if (r.done) return;
                try {
                    Image next=reader.acquireNextImage();
                    if (next == null) return;
                    if (r.image != null) { next.close(); return; }
                    r.image=next;
                    r.log("Image delivered: " + next.getWidth() + "x" + next.getHeight() + " fmt=" + next.getFormat() + " timestamp=" + next.getTimestamp());
                    r.completeIfReady();
                } catch (Exception e) { r.end("Image error: " + e); }
            }, worker);
            worker.postDelayed(r.timeout, 20000);
            manager.openCamera(opt.id, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice d) {
                    if (r.done) { d.close(); return; }
                    r.camera=d; r.log("OPEN OK");
                    r.configure();
                }
                @Override public void onDisconnected(CameraDevice d) { d.close(); r.end("Camera disconnected"); }
                @Override public void onError(CameraDevice d, int error) { d.close(); r.end("Camera error code " + error); }
            }, worker);
        } catch (Exception e) { r.end("Rejected: " + e); }
    }

    private long directorySize() {
        long sum=0; File[] files=directory.listFiles();
        if (files!=null) for(File f:files) if(f.isFile()) sum+=f.length();
        return sum;
    }
    void cancel() { if(active!=null) active.end("Cancelled"); }

    final class Run {
        final Options opt;
        final Runnable finished;
        final Runnable timeout = () -> end("Timeout: no complete capture within 20 seconds");
        boolean done;
        CameraCharacteristics parent, sensor;
        CameraDevice camera;
        CameraCaptureSession session;
        ImageReader reader;
        Size size;
        Image image;
        TotalCaptureResult result;
        Run(Options opt,Runnable finished){this.opt=opt;this.finished=finished;}
        void log(String line){CameraLab.this.log.accept(line);}

        @SuppressWarnings("unchecked")
        void configure() {
            try {
                CaptureRequest.Builder b = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
                b.addTarget(reader.getSurface());
                b.set(CaptureRequest.CONTROL_MODE, CameraMetadata.CONTROL_MODE_AUTO);
                if (opt.format == ImageFormat.JPEG) b.set(CaptureRequest.JPEG_QUALITY,(byte)100);
                OutputConfiguration out = new OutputConfiguration(reader.getSurface());
                if (!opt.physical.isEmpty()) out.setPhysicalCameraId(opt.physical);
                if (opt.max && Build.VERSION.SDK_INT>=31) {
                    b.set(CaptureRequest.SENSOR_PIXEL_MODE,CameraMetadata.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION);
                    out.addSensorPixelModeUsed(CameraMetadata.SENSOR_PIXEL_MODE_MAXIMUM_RESOLUTION);
                }
                if (opt.zoom != null) {
                    android.util.Range<Float> range=parent.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE);
                    if (range==null || !range.contains(opt.zoom) || !opt.physical.isEmpty())
                        throw new IllegalArgumentException("Zoom ratio not supported by selected camera route");
                    b.set(CaptureRequest.CONTROL_ZOOM_RATIO,opt.zoom);
                }
                CaptureRequest.Key<?> vendorKey=null;
                if (!opt.vendor.isEmpty()) {
                    if (opt.value==null) throw new IllegalArgumentException("Vendor value missing");
                    List<CaptureRequest.Key<?>> keys=parent.getAvailableCaptureRequestKeys();
                    if (keys!=null) for(CaptureRequest.Key<?> key:keys)
                        if(key.getName().equals(opt.vendor)) vendorKey=key;
                    if(vendorKey==null) throw new IllegalArgumentException("Vendor request key not advertised");
                    setVendorValue(b,vendorKey,opt.vendor,opt.value);
                    log("Vendor key accepted by request builder: " + opt.vendor);
                }
                CaptureRequest req=b.build();
                SessionConfiguration config=new SessionConfiguration(SessionConfiguration.SESSION_REGULAR,
                    Collections.singletonList(out), worker::post, new CameraCaptureSession.StateCallback() {
                        @Override public void onConfigured(CameraCaptureSession s) {
                            if(done){s.close();return;}
                            session=s;log("SESSION CONFIGURED");
                            try {
                                s.capture(req,new CameraCaptureSession.CaptureCallback(){
                                    @Override public void onCaptureCompleted(CameraCaptureSession s,CaptureRequest q,TotalCaptureResult res){
                                        if(done)return;result=res;log("CAPTURE RESULT frame="+res.getFrameNumber());
                                        completeIfReady();
                                    }
                                    @Override public void onCaptureFailed(CameraCaptureSession s,CaptureRequest q,CaptureFailure failure){
                                        end("Capture failed: reason="+failure.getReason()+" frame="+failure.getFrameNumber());
                                    }
                                    @Override public void onCaptureSequenceAborted(CameraCaptureSession s,int id){end("Capture sequence aborted");}
                                },worker);
                            } catch(Exception e){end("Capture request failed: "+e);}
                        }
                        @Override public void onConfigureFailed(CameraCaptureSession s){s.close();end("Session configuration rejected");}
                    });
                if(vendorKey!=null && parent.getAvailableSessionKeys()!=null && parent.getAvailableSessionKeys().contains(vendorKey)) {
                    config.setSessionParameters(req);
                    log("Vendor key included as session parameter");
                }
                camera.createCaptureSession(config);
            } catch(Exception e){end("Configuration failed: "+e);}
        }

        // Some vendor INT32 keys are exposed to Java as int[] rather than Integer.
        // Try the observed representation first and only retry a local type rejection.
        @SuppressWarnings("unchecked")
        void setVendorValue(CaptureRequest.Builder builder, CaptureRequest.Key<?> key, String name, int value) {
            CaptureRequest.Key<Object> typed = (CaptureRequest.Key<Object>)key;
            Object current = null;
            try { current=builder.get(typed); } catch(IllegalArgumentException ignored) { }
            boolean arrayFirst = current instanceof int[] ||
                (!(current instanceof Integer) && name.equals(VENDOR[1]));
            Object first = arrayFirst ? new int[]{value} : Integer.valueOf(value);
            Object second = arrayFirst ? Integer.valueOf(value) : new int[]{value};
            try {
                builder.set(typed,first);
                log("Vendor representation accepted: "+first.getClass().getSimpleName()+" value="+printable(first));
            } catch(IllegalArgumentException | ClassCastException firstError) {
                log("Vendor representation rejected locally: "+first.getClass().getSimpleName()+" "+firstError);
                try {
                    builder.set(typed,second);
                    log("Vendor representation accepted: "+second.getClass().getSimpleName()+" value="+printable(second));
                } catch(IllegalArgumentException | ClassCastException secondError) {
                    secondError.addSuppressed(firstError);
                    throw secondError;
                }
            }
        }

        void completeIfReady() {
            if(done || result==null || image==null)return;
            try {
                CaptureResult metadata=result;
                if(!opt.physical.isEmpty()){
                    CaptureResult physical=result.getPhysicalCameraResults().get(opt.physical);
                    if(physical==null)throw new IOException("No physical capture result for selected lens");
                    metadata=physical;
                }
                Long ts=metadata.get(CaptureResult.SENSOR_TIMESTAMP);
                if(ts==null || ts!=image.getTimestamp())throw new IOException("Image and result timestamps do not match");
                for(CaptureResult.Key<?> key : metadata.getKeys()){
                    String n=key.getName();
                    if(n.startsWith("android.sensor.") || n.startsWith("android.lens.") || n.startsWith("android.control.zoom") ||
                       n.toLowerCase(Locale.ROOT).contains("sensormode") || n.toLowerCase(Locale.ROOT).contains("current_mode") ||
                       n.toLowerCase(Locale.ROOT).contains("insensorzoom") || n.toLowerCase(Locale.ROOT).contains("remosaic"))
                        log(n+" = "+printable(metadata.get(key)));
                }
                String stem="capture-"+System.currentTimeMillis()+"-"+opt.id;
                for(Image.Plane p:image.getPlanes())
                    log("plane rowStride="+p.getRowStride()+" pixelStride="+p.getPixelStride()+" bytes="+p.getBuffer().remaining());
                if(opt.format==ImageFormat.RAW_SENSOR){
                    File dest=new File(directory,stem+".dng");
                    try(DngCreator creator=new DngCreator(sensor,metadata); OutputStream os=new BufferedOutputStream(new FileOutputStream(dest))){
                        creator.writeImage(os,image);
                    }catch(Exception e){dest.delete();log("DNG encoding rejected: "+e+"; retaining raw plane");savePlanes(stem);}
                    if(dest.exists())log("Saved "+dest.getName()+" bytes="+dest.length());
                } else if(opt.format==ImageFormat.JPEG) {
                    File dest=new File(directory,stem+".jpg");
                    writeBuffer(dest,image.getPlanes()[0].getBuffer());
                    log("Saved "+dest.getName()+" bytes="+dest.length());
                    BitmapFactory.Options bounds=new BitmapFactory.Options();
                    bounds.inJustDecodeBounds=true;
                    BitmapFactory.decodeFile(dest.getAbsolutePath(),bounds);
                    log("Encoded JPEG dimensions="+bounds.outWidth+"x"+bounds.outHeight+" mime="+bounds.outMimeType);
                    if(bounds.outWidth<=0||bounds.outHeight<=0){
                        end("FAIL: saved JPEG could not be decoded");return;
                    }
                    if(bounds.outWidth!=size.getWidth()||bounds.outHeight!=size.getHeight()){
                        end("OUTPUT SIZE MISMATCH: requested "+size+" but JPEG encoded "+bounds.outWidth+"x"+bounds.outHeight);
                        return;
                    }
                }else savePlanes(stem);
                end("PASS: image and matching metadata delivered; native detail still requires sample analysis");
            }catch(Exception e){end("Capture/sample validation failed: "+e);}
        }
        void savePlanes(String stem)throws IOException{
            int i=0;for(Image.Plane p:image.getPlanes()){
                File dest=new File(directory,stem+"-plane"+(i++)+".bin");
                writeBuffer(dest,p.getBuffer());log("Saved "+dest.getName()+" bytes="+dest.length());
            }
        }
        void end(String message) {
            if(done)return;done=true;
            worker.removeCallbacks(timeout);
            if(image!=null){image.close();image=null;}
            if(session!=null){session.close();session=null;}
            if(camera!=null){camera.close();camera=null;}
            if(reader!=null){reader.close();reader=null;}
            log(message);log("=== CAPTURE END ===");
            if(active==this)active=null;
            finished.run();
        }
    }
    private static void writeBuffer(File file,ByteBuffer source)throws IOException{
        ByteBuffer b=source.duplicate();byte[] chunk=new byte[65536];
        try(OutputStream os=new BufferedOutputStream(new FileOutputStream(file))){
            while(b.hasRemaining()){int n=Math.min(b.remaining(),chunk.length);b.get(chunk,0,n);os.write(chunk,0,n);}
        }catch(IOException e){file.delete();throw e;}
    }
}
