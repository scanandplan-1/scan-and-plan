package dev.scanplan;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.io.*;
import java.net.*;
import java.util.concurrent.*;

public class Main extends Activity {
    LinearLayout page;
    TextView status;
    android.content.SharedPreferences prefs;
    String server, access="", refresh="";
    final String[] cats={"tops","bottoms","dresses","outerwear","shoes","accessories"};
    final String[] labels={"Верх","Низ","Платья","Верхняя одежда","Обувь","Аксессуары"};
    ExecutorService worker=Executors.newSingleThreadExecutor();
    Uri photo,camera;
    Bitmap selectedPhoto;
    ImageView preview;
    int filter=0, generation=0;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);prefs=getSharedPreferences("account",0);
        server="https://omarchy-2.tailb1c6fc.ts.net";refresh=prefs.getString("refresh","");
        if(b!=null && b.getString("camera")!=null)camera=Uri.parse(b.getString("camera"));
        if(refresh.isEmpty())login();else wardrobe();
    }
    @Override public void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);if(camera!=null)b.putString("camera",camera.toString());}
    int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    LinearLayout shell, header, footer;
    String currentTitle="";
    @Override public void onBackPressed(){
        if(refresh.isEmpty() || currentTitle.equals("Гардероб")){super.onBackPressed();return;}
        if(currentTitle.equals("Настройки"))profile();
        else if(currentTitle.equals("Новый образ") || currentTitle.equals("Сохранённый образ"))looks();
        else wardrobe();
    }
    boolean dark;
    int ink, surface, paper;
    final int orange=0xffff6400;
    final LinkedHashSet<String> picks=new LinkedHashSet<>();
    android.graphics.drawable.GradientDrawable pill(int color,int radius){
        android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();
        shape.setColor(color);shape.setCornerRadius(dp(radius));return shape;
    }
    void screen(String title){
        generation++;
        currentTitle=title;
        dark=prefs.getBoolean("dark",false);
        ink=dark?0xfffaf8f3:0xff181815;surface=dark?0xff292925:0xfff7f6f0;paper=dark?0xff191918:0xffecece6;
        shell=new LinearLayout(this);shell.setOrientation(1);shell.setBackgroundColor(paper);
        shell.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(dp(18),i.getSystemWindowInsetTop()+dp(8),dp(18),i.getSystemWindowInsetBottom()+dp(8));return i;});
        setContentView(shell);
        header=new LinearLayout(this);header.setGravity(Gravity.CENTER);shell.addView(header);
        TextView brand=new TextView(this);brand.setText("SCAN & PLAN");brand.setLetterSpacing(.18f);brand.setTextSize(11);brand.setTextColor(ink);brand.setGravity(Gravity.CENTER);
        header.addView(brand,new LinearLayout.LayoutParams(0,dp(44),1));
        if(!refresh.isEmpty() && !title.equals("Гардероб") && !title.equals("Профиль") && !title.equals("Образы"))chip(header,"Назад",false,this::onBackPressed);
        else chip(header,dark?"Светлая":"Тёмная",false,()->{prefs.edit().putBoolean("dark",!dark).apply();if(refresh.isEmpty())login();else wardrobe();});
        ScrollView scroll=new ScrollView(this);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        page=new LinearLayout(this);page.setOrientation(1);page.setPadding(0,dp(14),0,dp(12));scroll.addView(page);
        TextView h=text(title);h.setTextSize(29);h.setTypeface(Typeface.DEFAULT,Typeface.BOLD);status=text("");
        footer=new LinearLayout(this);shell.addView(footer);
    }
    TextView text(String value){TextView v=new TextView(this);v.setTextColor(ink);v.setText(value);page.addView(v);return v;}
    EditText field(String hint,String value){EditText e=new EditText(this);e.setSingleLine();e.setTextColor(ink);e.setHintTextColor(dark?0xffbbbbbb:0xff666660);e.setBackground(pill(surface,14));e.setPadding(dp(14),dp(8),dp(14),dp(8));e.setHint(hint);e.setText(value);page.addView(e);return e;}
    Button chip(LinearLayout parent,String label,boolean active,Runnable action){
        Button b=new Button(this);b.setAllCaps(false);b.setTextSize(12);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(8),0,dp(8),0);b.setTextColor(active?paper:ink);b.setBackground(pill(active?ink:surface,24));b.setText(label);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(parent==header?-2:0,dp(42),parent==header?0:1);lp.setMargins(dp(2),dp(3),dp(2),dp(3));parent.addView(b,lp);b.setOnClickListener(v->action.run());return b;
    }
    Button btn(String label,Runnable action){Button b=new Button(this);b.setAllCaps(false);b.setText(label);b.setTextColor(0xff171713);b.setBackground(pill(orange,28));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(48));lp.topMargin=dp(8);page.addView(b,lp);b.setOnClickListener(v->action.run());return b;}
    Spinner spinner(String[] options,int pos){Spinner s=new Spinner(this);s.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,options));s.setSelection(Math.max(0,pos));page.addView(s);return s;}
    interface Job{void run()throws Exception;}
    void job(Job j){int gen=generation;status.setText("Загрузка…");page.setEnabled(false);for(int i=0;i<page.getChildCount();i++)page.getChildAt(i).setEnabled(false);
        worker.execute(()->{try{j.run();}catch(Exception e){runOnUiThread(()->{if(gen==generation)status.setText(e.getMessage());});}finally{runOnUiThread(()->{if(gen==generation){page.setEnabled(true);for(int i=0;i<page.getChildCount();i++)page.getChildAt(i).setEnabled(true);if("Загрузка…".contentEquals(status.getText()))status.setText("");}});}});
    }
    JSONObject obj(Object... p)throws JSONException{JSONObject j=new JSONObject();for(int i=0;i<p.length;i+=2)j.put((String)p[i],p[i+1]);return j;}
    static byte[] read(InputStream in,int max)throws IOException{try(InputStream src=in;ByteArrayOutputStream o=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=src.read(b))!=-1){if(o.size()+n>max)throw new IOException("Слишком большой файл");o.write(b,0,n);}return o.toByteArray();}}
    byte[] request(String method,String path,String type,byte[] body,boolean auth,boolean retry)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(server+"/api/v1"+path).openConnection();
        c.setConnectTimeout(8000);c.setReadTimeout(180000);c.setInstanceFollowRedirects(false);c.setRequestMethod(method);
        try{if(auth)c.setRequestProperty("Authorization","Bearer "+access);
            if(body!=null){c.setDoOutput(true);c.setRequestProperty("Content-Type",type);try(OutputStream out=c.getOutputStream()){out.write(body);}}
            int code=c.getResponseCode();
            if(code==401 && auth && retry){try{tokens(json("POST","/auth/refresh",obj("refresh_token",refresh),false));}catch(Exception e){if(e instanceof AuthError){clear();runOnUiThread(this::login);}throw e;}return request(method,path,type,body,true,false);}
            if(code>=300){String m="HTTP "+code;try{Object detail=new JSONObject(new String(read(c.getErrorStream(),100000),"UTF-8")).opt("detail");if(detail instanceof String)m=(String)detail;}catch(Exception ignored){}if(code==401)throw new AuthError(m);throw new IOException(m);}
            return code==204?new byte[0]:read(c.getInputStream(),24000000);
        }finally{c.disconnect();}
    }
    static class AuthError extends IOException{AuthError(String m){super(m);}}
    JSONObject json(String method,String path,JSONObject data,boolean auth)throws Exception{byte[] b=request(method,path,"application/json",data==null?null:data.toString().getBytes("UTF-8"),auth,true);return b.length==0?new JSONObject():new JSONObject(new String(b,"UTF-8"));}
    void tokens(JSONObject j)throws Exception{access=j.getString("access_token");refresh=j.getString("refresh_token");prefs.edit().putString("refresh",refresh).apply();}
    void clear(){access="";refresh="";prefs.edit().remove("refresh").apply();}
    void login(){screen("Scan and Plan");text("Ваш виртуальный гардероб");EditText email=field("Email",""),pw=field("Пароль (от 12 символов)","");pw.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD);
        for(boolean reg:new boolean[]{false,true})btn(reg?"Создать аккаунт":"Войти",()->{String e=email.getText().toString().trim(),p=pw.getText().toString();job(()->{JSONObject data=obj("email",e,"password",p);if(reg)json("POST","/auth/register",data,false);tokens(json("POST","/auth/login",data,false));runOnUiThread(this::wardrobe);});});
    }
    void tabs(String current){
        chip(footer,"Гардероб",current.equals("ward"),this::wardrobe);
        chip(footer,"Образы",current.equals("looks"),this::looks);
        chip(footer,"Профиль",current.equals("profile"),this::profile);
    }
    void profile(){
        screen("Профиль");tabs("profile");TextView mark=text("М");mark.setTextSize(70);text("Мой гардероб");
        btn("Настройки",()->{screen("Настройки");text("Оформление");btn("Светлая",()->theme(false));btn("Тёмная",()->theme(true));tabs("profile");});
        btn("Мои образы",this::looks);btn("Добавить вещь",()->itemForm(null));
        btn("Выйти",()->job(()->{json("POST","/auth/logout",obj("refresh_token",refresh),false);clear();picks.clear();runOnUiThread(this::login);}));
    }
    void theme(boolean enabled){prefs.edit().putBoolean("dark",enabled).apply();profile();}
    void wardrobe(){
        screen("Гардероб");tabs("ward");
        LinearLayout summary=new LinearLayout(this);summary.setGravity(Gravity.CENTER_VERTICAL);summary.setBackground(pill(surface,18));page.addView(summary);
        TextView count=new TextView(this);count.setTextColor(ink);count.setTextSize(26);count.setPadding(dp(12),0,0,0);summary.addView(count);
        TextView caption=new TextView(this);caption.setText("Вещи в гардеробе");caption.setTextColor(ink);caption.setGravity(Gravity.CENTER);summary.addView(caption,new LinearLayout.LayoutParams(0,-2,2));Button scan=chip(summary,"Скан",false,()->itemForm(null));scan.setBackground(pill(orange,24));scan.setTextColor(Color.BLACK);
        LinearLayout filters=new LinearLayout(this);page.addView(filters);
        String[] options={"Все","Верх","Низ"};
        for(int i=0;i<3;i++){final int index=i;chip(filters,options[i],filter==i,()->{filter=index;wardrobe();});}
        chip(filters,"Фильтры",filter>2,()->{String[] all=new String[7];all[0]="Все категории";System.arraycopy(labels,0,all,1,6);new AlertDialog.Builder(this).setTitle("Категории").setItems(all,(d,k)->{filter=k;wardrobe();}).show();});
        LinearLayout grid=new LinearLayout(this);grid.setOrientation(1);page.addView(grid);
        Button create=btn("Собрать образ",()->lookForm(null));
        job(()->{JSONArray rows=json("GET","/clothing-items",null,true).getJSONArray("items");runOnUiThread(()->{
            count.setText(String.format(Locale.ROOT,"%02d",rows.length()));LinearLayout row=null;int shown=0;
            for(int i=0;i<rows.length();i++){
                JSONObject item=rows.optJSONObject(i);if(filter>0&&!cats[filter-1].equals(item.optString("category")))continue;
                if(shown++%2==0){row=new LinearLayout(this);grid.addView(row);}
                LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(6),dp(6),dp(6),dp(10));card.setBackground(pill(surface,16));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(3),dp(5),dp(3),dp(5));row.addView(card,lp);
                String id=item.optString("id");Button pick=new Button(this);pick.setAllCaps(false);pick.setTextSize(12);pick.setBackground(pill(paper,20));pick.setTextColor(ink);pick.setText(picks.contains(id)?"Выбрано":"Выбрать");card.addView(pick);pick.setOnClickListener(v->{if(!picks.remove(id))picks.add(id);pick.setText(picks.contains(id)?"Выбрано":"Выбрать");create.setText("Собрать образ · "+picks.size());});
                ImageView img=new ImageView(this);card.addView(img,-1,dp(160));loadPicture(img,item);
                TextView name=new TextView(this);name.setTextColor(ink);name.setText(item.optString("name"));card.addView(name);card.setOnClickListener(v->itemForm(item));
            }
            if(shown%2==1)row.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
            if(shown==0)text("Вещей пока нет");
            create.setText("Собрать образ · "+picks.size());
        });});
    }
    void picture(JSONObject r){ImageView v=new ImageView(this);v.setContentDescription(r.optString("name"));v.setBackgroundColor(Color.WHITE);page.addView(v,-1,dp(135));loadPicture(v,r);}
    void loadPicture(ImageView v,JSONObject r){int gen=generation;worker.execute(()->{if(gen!=generation)return;try{byte[] b=request("GET","/clothing-items/"+r.getString("id")+"/image",null,null,true,true);Bitmap bmp=BitmapFactory.decodeByteArray(b,0,b.length);runOnUiThread(()->{if(gen==generation)v.setImageBitmap(bmp);});}catch(Exception e){runOnUiThread(()->{if(gen==generation)status.setText("Не удалось загрузить фото");});}});}
    void confirm(String title,Runnable yes){new AlertDialog.Builder(this).setMessage(title).setNegativeButton("Отмена",null).setPositiveButton("Удалить",(d,w)->yes.run()).show();}
    void itemForm(JSONObject r){screen(r==null?"Сканирование":"Вещь");photo=null;selectedPhoto=null;EditText name=field("Название",r==null?"":r.optString("name"));Spinner cat=spinner(labels,r==null?0:Arrays.asList(cats).indexOf(r.optString("category")));
        if(r==null){preview=new ImageView(this);page.addView(preview,-1,dp(150));btn("Выбрать из галереи",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.setType("image/*");startActivityForResult(i,1);});btn("Снять фото",()->{try{ContentValues values=new ContentValues();values.put(MediaStore.Images.Media.DISPLAY_NAME,"ScanPlan-"+System.currentTimeMillis()+".jpg");values.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");camera=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);Intent i=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);i.putExtra(MediaStore.EXTRA_OUTPUT,camera);i.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivityForResult(i,2);}catch(Exception e){status.setText("Камера недоступна");}});}else picture(r);
        btn("Сохранить",()->{String n=name.getText().toString().trim(),c=cats[cat.getSelectedItemPosition()];job(()->{if(n.isEmpty())throw new IOException("Введите название");if(r==null)upload(n,c);else json("PATCH","/clothing-items/"+r.getString("id"),obj("name",n,"category",c),true);runOnUiThread(this::wardrobe);});});
        if(r!=null)btn("Удалить вещь",()->confirm("Удалить вещь?",()->job(()->{json("DELETE","/clothing-items/"+r.getString("id"),null,true);runOnUiThread(this::wardrobe);})));btn("Назад",this::wardrobe);}
    protected void onActivityResult(int req,int res,Intent data){
        super.onActivityResult(req,res,data);
        if(res!=RESULT_OK || (req!=1 && req!=2)) return;
        if(preview==null)itemForm(null);
        Uri source=req==2?camera:(data==null?null:data.getData());
        if(source==null)return;
        try {
            Bitmap bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),source),(decoder,info,src)->{
                android.util.Size size=info.getSize();
                float scale=Math.min(1f,1600f/Math.max(size.getWidth(),size.getHeight()));
                decoder.setTargetSize(Math.max(1,Math.round(size.getWidth()*scale)),Math.max(1,Math.round(size.getHeight()*scale)));
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
            CropView crop=new CropView(this,bitmap);
            new AlertDialog.Builder(this).setTitle("Обведите вещь пальцем").setView(crop)
                .setNegativeButton("Отмена",null)
                .setNeutralButton("Всё фото",(d,w)->selectPhoto(bitmap))
                .setPositiveButton("Применить",(d,w)->selectPhoto(crop.result())).show();
        } catch(Exception e){status.setText("Фото не читается");}
    }
    void selectPhoto(Bitmap bitmap){
        selectedPhoto=bitmap;
        preview.setImageBitmap(bitmap);
    }
    void upload(String name,String cat)throws Exception{
        if(selectedPhoto==null)throw new IOException("Выберите фотографию");
        ByteArrayOutputStream jpeg=new ByteArrayOutputStream();
        selectedPhoto.compress(Bitmap.CompressFormat.JPEG,94,jpeg);
        byte[] img=jpeg.toByteArray();
        String b="Scan"+UUID.randomUUID();ByteArrayOutputStream out=new ByteArrayOutputStream();String head="--"+b+"\r\nContent-Disposition: form-data; name=\"name\"\r\n\r\n"+name+"\r\n--"+b+"\r\nContent-Disposition: form-data; name=\"category\"\r\n\r\n"+cat+"\r\n--"+b+"\r\nContent-Disposition: form-data; name=\"photo\"; filename=\"item.jpg\"\r\nContent-Type: application/octet-stream\r\n\r\n";out.write(head.getBytes("UTF-8"));out.write(img);out.write(("\r\n--"+b+"--\r\n").getBytes("UTF-8"));request("POST","/clothing-items","multipart/form-data; boundary="+b,out.toByteArray(),true,true);}
    void looks(){screen("Образы");tabs("looks");btn("Собрать образ",()->lookForm(null));job(()->{JSONArray rows=json("GET","/outfits",null,true).getJSONArray("items");runOnUiThread(()->{if(rows.length()==0)text("Сохранённых образов пока нет");for(int i=0;i<rows.length();i++){JSONObject r=rows.optJSONObject(i);btn(r.optString("name"),()->showLook(r));}});});}
    void showLook(JSONObject r){screen(r.optString("name"));Board board=new Board(this,r,false);page.addView(board,-1,dp(380));JSONArray list=r.optJSONArray("items");for(int i=0;i<list.length();i++)board.addItem(list.optJSONObject(i));btn("Изменить",()->lookForm(r));btn("Удалить образ",()->confirm("Удалить образ?",()->job(()->{json("DELETE","/outfits/"+r.getString("id"),null,true);runOnUiThread(this::looks);})));btn("Назад",this::looks);}
    void lookForm(JSONObject r){screen("Новый образ");EditText name=field("Название образа",r==null?"":r.optString("name"));LinkedHashSet<String> chosen=r==null?new LinkedHashSet<>(picks):new LinkedHashSet<>();if(r!=null){JSONArray a=r.optJSONArray("items");for(int i=0;i<a.length();i++)chosen.add(a.optJSONObject(i).optString("id"));}Board board=new Board(this,r,true);page.addView(board,-1,dp(380));text("Выберите вещи и перетащите их на холсте");if(r!=null){JSONArray list=r.optJSONArray("items");for(int j=0;j<list.length();j++)board.addItem(list.optJSONObject(j));}job(()->{JSONArray rows=json("GET","/clothing-items",null,true).getJSONArray("items");runOnUiThread(()->{for(int i=0;i<rows.length();i++){JSONObject row=rows.optJSONObject(i);String id=row.optString("id");picture(row);CheckBox cb=new CheckBox(this);cb.setText(row.optString("name"));if(r==null&&chosen.contains(id))board.addItem(row);cb.setTextColor(ink);cb.setChecked(chosen.contains(id));page.addView(cb);cb.setOnCheckedChangeListener((v,on)->{if(on){chosen.add(id);board.addItem(row);}else{chosen.remove(id);board.removeItem(id);}});}btn("Сохранить образ",()->{String n=name.getText().toString().trim();job(()->{if(n.isEmpty()||chosen.isEmpty())throw new IOException("Введите название и выберите вещи");JSONObject saved=json(r==null?"POST":"PATCH",r==null?"/outfits":"/outfits/"+r.getString("id"),obj("name",n,"clothing_item_ids",new JSONArray(chosen),"layout",board.snapshot()),true);runOnUiThread(()->showLook(saved));});});btn("Назад",this::looks);});});}
}
