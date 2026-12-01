package com.gshandmade.app;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.text.TextWatcher;
import android.text.Editable;
import org.json.*;
import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
  private static final String API_KEY="AIzaSyB5JiezmpCfSGgC7PR--hiGC6gV-rCViw0";
  private static final String DB="https://firestore.googleapis.com/v1/projects/gs-handmade-3c992/databases/(default)/documents/products?key="+API_KEY;
  private final int ink=Color.rgb(28,45,38), gold=Color.rgb(197,164,103), cream=Color.rgb(250,248,242);
  private LinearLayout root, list; private EditText search; private TextView status;
  private final ArrayList<JSONObject> products=new ArrayList<>();
  private final ExecutorService executor=Executors.newFixedThreadPool(4);

  @Override public void onCreate(Bundle b){super.onCreate(b); getWindow().setStatusBarColor(ink); getWindow().setNavigationBarColor(ink); showShop(); loadProducts();}
  private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
  private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
  private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
  private void pad(View v,int a){v.setPadding(a,a,a,a);}
  private void showShop(){
    root=column();root.setBackgroundColor(cream);
    LinearLayout top=column();top.setBackgroundColor(ink);pad(top,20);
    TextView brand=text("GS  HANDMADE",23,Color.WHITE,true);top.addView(brand);
    TextView tagline=text("THOUGHTFUL GIVING  ·  MADE WITH LOVE",10,gold,true);top.addView(tagline);
    TextView hero=text("Little things,\nmade special.",30,Color.WHITE,true); LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);hp.topMargin=24;top.addView(hero,hp);
    TextView sub=text("Discover handcrafted gifts and unique creations.",14,Color.rgb(235,230,218),false);top.addView(sub);
    root.addView(top);
    search=new EditText(this);search.setSingleLine(true);search.setHint("Search handmade products");search.setTextSize(15);search.setBackgroundColor(Color.WHITE);pad(search,14);
    LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(-1,-2);sp.setMargins(16,16,16,8);root.addView(search,sp);
    status=text("Discover something special",13,ink,true);pad(status,16);root.addView(status);
    ScrollView scroll=new ScrollView(this);list=column();pad(list,12);scroll.addView(list);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
    LinearLayout nav=row();nav.setBackgroundColor(Color.WHITE);
    String[] tabs={"⌂  Home","♡  Wishlist","▣  Cart","○  Profile"};
    for(String tab:tabs){TextView t=text(tab,12,ink,true);t.setGravity(Gravity.CENTER);t.setPadding(4,16,4,16);nav.addView(t,new LinearLayout.LayoutParams(0,-2,1));}
    root.addView(nav);setContentView(root);
    search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){renderProducts();}public void afterTextChanged(Editable e){}});
  }
  private String readResponse(InputStream in)throws Exception{ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toString("UTF-8");}
  private void loadProducts(){
    status.setText("Connecting to handmade collection…");
    executor.execute(()->{try{
      ArrayList<JSONObject> loaded=new ArrayList<>();String pageToken=null;
      do{
        String u=DB+"&pageSize=100"+(pageToken==null||pageToken.isEmpty()?"":"&pageToken="+URLEncoder.encode(pageToken,"UTF-8"));
        HttpURLConnection conn=(HttpURLConnection)new URL(u).openConnection();conn.setConnectTimeout(20000);conn.setReadTimeout(20000);conn.setRequestMethod("GET");conn.setRequestProperty("Accept","application/json");
        int code=conn.getResponseCode();InputStream stream=(code>=200&&code<300)?conn.getInputStream():conn.getErrorStream();String body=stream==null?"":readResponse(stream);conn.disconnect();
        if(code<200||code>=300){String message=body;try{message=new JSONObject(body).getJSONObject("error").optString("message",body);}catch(Exception ignored){}throw new IOException("HTTP "+code+": "+message);}
        JSONObject data=new JSONObject(body);JSONArray docs=data.optJSONArray("documents");
        if(docs!=null)for(int i=0;i<docs.length();i++){JSONObject doc=docs.getJSONObject(i);JSONObject fields=doc.optJSONObject("fields");if(fields!=null){JSONObject p=decodeFields(fields);p.put("_id",doc.optString("name"));loaded.add(p);}}
        pageToken=data.optString("nextPageToken","");
      }while(pageToken!=null&&!pageToken.isEmpty());
      products.clear();products.addAll(loaded);
      runOnUiThread(()->{status.setText(products.size()+" thoughtfully made finds");renderProducts();});
    }catch(Exception e){String message=e.getMessage()==null?e.toString():e.getMessage();android.util.Log.e("GSHandmade","Firestore product load failed",e);runOnUiThread(()->{status.setText("Firebase connection error: "+message);});}});
  }
  private JSONObject decodeFields(JSONObject f)throws Exception{
    JSONObject o=new JSONObject();Iterator<String> it=f.keys();while(it.hasNext()){String k=it.next();JSONObject v=f.getJSONObject(k);Object x=null;
      if(v.has("stringValue"))x=v.getString("stringValue");else if(v.has("integerValue"))x=Long.parseLong(v.getString("integerValue"));else if(v.has("doubleValue"))x=v.getDouble("doubleValue");else if(v.has("booleanValue"))x=v.getBoolean("booleanValue");else if(v.has("arrayValue")){JSONArray a=v.getJSONObject("arrayValue").optJSONArray("values");JSONArray b=new JSONArray();if(a!=null)for(int i=0;i<a.length();i++){JSONObject z=a.getJSONObject(i);if(z.has("stringValue"))b.put(z.getString("stringValue"));}x=b;}
      if(x!=null)o.put(k,x);
    }return o;
  }
  private String productImage(JSONObject p){JSONArray a=p.optJSONArray("imageUrls");if(a!=null&&a.length()>0)return a.optString(0);return p.optString("imageUrl","");}
  private void renderProducts(){
    if(list==null)return;list.removeAllViews();String term=search==null?"":search.getText().toString().toLowerCase(Locale.ROOT);int count=0;
    for(JSONObject p:products){String name=p.optString("name","Handmade creation");String desc=p.optString("description","");if(!(name+" "+desc).toLowerCase(Locale.ROOT).contains(term))continue;count++;
      LinearLayout card=column();card.setBackgroundColor(Color.WHITE);pad(card,12);LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.setMargins(0,0,0,14);card.setElevation(2);list.addView(card,cp);
      ImageView image=new ImageView(this);image.setBackgroundColor(Color.rgb(246,241,233));image.setScaleType(ImageView.ScaleType.CENTER_CROP);card.addView(image,new LinearLayout.LayoutParams(-1,330));
      String url=productImage(p);
      if(!url.isEmpty())executor.execute(()->{
        HttpURLConnection conn=null;
        try{
          URL imageUrl=new URL(url.trim());
          conn=(HttpURLConnection)imageUrl.openConnection();
          conn.setInstanceFollowRedirects(true);
          conn.setConnectTimeout(20000);
          conn.setReadTimeout(25000);
          conn.setRequestProperty("User-Agent","Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36");
          conn.setRequestProperty("Accept","image/avif,image/webp,image/apng,image/svg+xml,image/*,*/*;q=0.8");
          int code=conn.getResponseCode();
          if(code<200||code>=300)throw new IOException("HTTP "+code);
          byte[] bytes;
          try(InputStream in=conn.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);bytes=out.toByteArray();
          }
          Bitmap bm=BitmapFactory.decodeByteArray(bytes,0,bytes.length);
          if(bm==null)throw new IOException("Unsupported image data");
          runOnUiThread(()->image.setImageBitmap(bm));
        }catch(Exception ex){
          android.util.Log.e("GSHandmade","Image failed for "+p.optString("name")+" URL="+url,ex);
          runOnUiThread(()->{image.setBackgroundColor(Color.rgb(239,233,222));image.setImageDrawable(null);});
        }finally{if(conn!=null)conn.disconnect();}
      });
      TextView title=text(name,18,ink,true);LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(-1,-2);tp.topMargin=12;card.addView(title,tp);
      TextView price=text("₹"+p.optString("price","—"),17,ink,true);card.addView(price);
      if(!desc.isEmpty()){TextView d=text(desc,13,Color.DKGRAY,false);d.setMaxLines(2);card.addView(d);}
      TextView action=text("VIEW DETAILS   →",11,gold,true);LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-1,-2);ap.topMargin=12;card.addView(action,ap);
    }
    if(count==0)list.addView(text(products.isEmpty()?"Your next favourite handmade find is on its way.":"No products match your search.",14,ink,false));
  }
  @Override public void onBackPressed(){super.onBackPressed();}
  @Override protected void onDestroy(){executor.shutdownNow();super.onDestroy();}
}