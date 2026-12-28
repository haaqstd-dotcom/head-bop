package app.bop;
import android.app.Activity; import android.content.Intent; import android.net.Uri; import android.os.Bundle;
import android.util.Base64; import android.media.*; import android.graphics.BitmapFactory; import android.webkit.*; import android.widget.Toast; import java.io.OutputStream;
public class Main extends Activity {
  ValueCallback<Uri[]> pick;
  public void onCreate(Bundle b) {
    super.onCreate(b);
    WebView w = new WebView(this); setContentView(w);
    w.setFitsSystemWindows(true);
    w.getSettings().setJavaScriptEnabled(true); w.getSettings().setDomStorageEnabled(true);
    w.setWebViewClient(new WebViewClient() { public boolean shouldOverrideUrlLoading(WebView v, String u) { return !u.startsWith(BuildUrl.URL); } });
    w.addJavascriptInterface(this, "App");
    w.setWebChromeClient(new WebChromeClient() {
      public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
        if (pick != null) pick.onReceiveValue(null);
        pick = cb; startActivityForResult(p.createIntent(), 1); return true;
      }
    });
    w.loadUrl(BuildUrl.URL);
  }
  static final int N=720; MediaCodec enc; MediaMuxer mux; int track, count; java.io.File out;
  @JavascriptInterface public boolean begin() {
    try {
      out = new java.io.File(getCacheDir(), "headbop.mp4"); count = 0; track = -1;
      MediaFormat f = MediaFormat.createVideoFormat("video/avc", N, N);
      f.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
      f.setInteger(MediaFormat.KEY_BIT_RATE, 5000000); f.setInteger(MediaFormat.KEY_FRAME_RATE, 30); f.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);
      enc = MediaCodec.createEncoderByType("video/avc"); enc.configure(f, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE); enc.start();
      mux = new MediaMuxer(out.getPath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4); return true;
    } catch (Exception e) { return false; }
  }
  @JavascriptInterface public boolean frame(String url) {
    try {
      byte[] jpg = Base64.decode(url.substring(url.indexOf(',') + 1), Base64.DEFAULT);
      int[] px = new int[N*N]; BitmapFactory.decodeByteArray(jpg, 0, jpg.length).getPixels(px, 0, N, 0, 0, N, N);
      int i; while ((i = enc.dequeueInputBuffer(10000)) < 0) drain(false);
      Image im = enc.getInputImage(i); Image.Plane[] p = im.getPlanes();
      for (int y = 0; y < N; y++) for (int x = 0; x < N; x++) {
        int c = px[y*N+x], r = (c>>16)&255, g = (c>>8)&255, b = c&255;
        p[0].getBuffer().put(y*p[0].getRowStride() + x*p[0].getPixelStride(), (byte)(((66*r+129*g+25*b+128)>>8)+16));
        if ((x&1)==0 && (y&1)==0) {
          p[1].getBuffer().put((y/2)*p[1].getRowStride() + (x/2)*p[1].getPixelStride(), (byte)(((-38*r-74*g+112*b+128)>>8)+128));
          p[2].getBuffer().put((y/2)*p[2].getRowStride() + (x/2)*p[2].getPixelStride(), (byte)(((112*r-94*g-18*b+128)>>8)+128));
        }
      }
      enc.queueInputBuffer(i, 0, N*N*3/2, count++ * 1000000L / 30, 0); drain(false); return true;
    } catch (Exception e) { return false; }
  }
  void drain(boolean end) {
    MediaCodec.BufferInfo info = new MediaCodec.BufferInfo(); int tries = 0;
    while (true) {
      int o = enc.dequeueOutputBuffer(info, 10000);
      if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) { track = mux.addTrack(enc.getOutputFormat()); mux.start(); }
      else if (o >= 0) {
        if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && info.size > 0) mux.writeSampleData(track, enc.getOutputBuffer(o), info);
        enc.releaseOutputBuffer(o, false);
        if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return;
      } else if (o == MediaCodec.INFO_TRY_AGAIN_LATER) { if (!end) return; if (++tries > 500) throw new RuntimeException("timeout"); }
    }
  }
  @JavascriptInterface public boolean done() {
    try {
      int i; while ((i = enc.dequeueInputBuffer(10000)) < 0) drain(false);
      enc.queueInputBuffer(i, 0, 0, count * 1000000L / 30, MediaCodec.BUFFER_FLAG_END_OF_STREAM); drain(true);
      enc.stop(); enc.release(); mux.stop(); mux.release(); return true;
    } catch (Exception e) { return false; }
  }
  @JavascriptInterface public void save() {
    startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/mp4").putExtra(Intent.EXTRA_TITLE, "headbop.mp4"), 2);
  }
  protected void onActivityResult(int q, int r, Intent i) {
    if (q == 1 && pick != null) { pick.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(r, i)); pick = null; }
    if (q == 2 && r == RESULT_OK && i != null) {
      try { OutputStream o = getContentResolver().openOutputStream(i.getData()); java.io.FileInputStream in = new java.io.FileInputStream(out); byte[] buf = new byte[65536]; int n; while ((n = in.read(buf)) > 0) o.write(buf, 0, n); in.close(); o.close();
        Toast.makeText(this, "Video tersimpan", Toast.LENGTH_SHORT).show();
      } catch (Exception e) { Toast.makeText(this, "Gagal simpan", Toast.LENGTH_LONG).show(); }
    }
  }
}
