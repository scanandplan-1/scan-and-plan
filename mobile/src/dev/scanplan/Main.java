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
        super.onCreate(b);sans=Typeface.create(Typeface.createFromAsset(getAssets(),"fonts/Manrope.ttf"),500,false);mono=Typeface.createFromAsset(getAssets(),"fonts/PlexMono.ttf");prefs=getSharedPreferences("account",0);
        server="https://ubuntu.tailb1c6fc.ts.net";refresh=prefs.getString("refresh","");
        if(b!=null && b.getString("camera")!=null)camera=Uri.parse(b.getString("camera"));
        if(refresh.isEmpty())login();else wardrobe();
    }
    @Override public void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);if(camera!=null)b.putString("camera",camera.toString());}
    int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    LinearLayout shell, header, footer;
    String currentTitle="";
    Runnable backAction;
    @Override public void onBackPressed(){
        if(backAction!=null){backAction.run();return;}
        if(refresh.isEmpty() || currentTitle.equals("Гардероб")){super.onBackPressed();return;}
        if(currentTitle.equals("Настройки"))profile();
        else if(currentTitle.equals("Новый образ") || currentTitle.equals("Сохранённый образ"))looks();
        else wardrobe();
    }
    boolean dark;
    int ink, surface, paper;
    int orange;
    Typeface sans,mono;
    final LinkedHashSet<String> picks=new LinkedHashSet<>();
    android.graphics.drawable.GradientDrawable pill(int color,int radius){
        android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();
        shape.setColor(color);shape.setCornerRadius(dp(radius));return shape;
    }
    FrameLayout stage;
    boolean dissolveNext;
    final android.view.animation.Interpolator easeOut = t -> 1-(1-t)*(1-t)*(1-t);
    final android.view.animation.Interpolator easeBoth = t -> t<.5f ? 4*t*t*t : 1-(float)Math.pow(-2*t+2,3)/2;

    void installScreen(){
        if(stage==null){
            stage=new FrameLayout(this);
            // The stage stays attached while tab transitions replace its children.
            stage.setOnApplyWindowInsetsListener((view,insets)->{
                if(Build.VERSION.SDK_INT>=30){
                    android.graphics.Insets safe=insets.getInsets(WindowInsets.Type.systemBars()
                        |WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                    view.setPadding(safe.left,safe.top,safe.right,safe.bottom);
                }else{
                    view.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
                }
                return insets;
            });
            setContentView(stage);
            stage.requestApplyInsets();
        }else{
            android.transition.Transition effect;
            if(dissolveNext){
                effect=new android.transition.Fade();
                effect.setDuration(250).setInterpolator(easeBoth);
            }else{
                effect=new android.transition.TransitionSet()
                    .addTransition(new android.transition.ChangeBounds())
                    .addTransition(new android.transition.Fade());
                effect.setDuration(240).setInterpolator(easeOut);
            }
            android.transition.TransitionManager.beginDelayedTransition(stage,effect);
            stage.removeAllViews();
        }
        dissolveNext=false;
        stage.addView(shell);
    }

    void buttonStyle(Button button,int background,int foreground){
        button.setAllCaps(false);
        button.setTypeface(sans);
        button.setStateListAnimator(null);
        button.setBackgroundTintList(null);
        button.setBackground(pill(background,27));
        button.setTextColor(foreground);
    }
    void markPicked(Button button,boolean selected){
        buttonStyle(button,selected?orange:paper,selected?Color.BLACK:ink);
        button.setText(selected?"✓  Выбрано":"Выбрать");
        button.setSelected(selected);
    }
    void panel(String title,boolean fromRight,String message,String[] choices,java.util.function.IntConsumer select){
        panel(title,fromRight,message,choices,fromRight?filter:-1,select);
    }
    void panel(String title,boolean fromRight,String message,String[] choices,int activeChoice,java.util.function.IntConsumer select){
        Dialog dialog=new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout box=new LinearLayout(this);
        box.setOrientation(1);
        box.setPadding(dp(20),dp(24),dp(20),dp(24));
        box.setBackgroundColor(surface);
        TextView heading=new TextView(this);
        heading.setText(title);heading.setTextColor(ink);heading.setTextSize(24);box.addView(heading);
        Button close=new Button(this);buttonStyle(close,paper,ink);close.setText("Закрыть");close.setOnClickListener(v->dialog.dismiss());box.addView(close);
        if(message!=null){
            TextView detail=new TextView(this);
            detail.setText(message);detail.setTextColor(ink);detail.setPadding(0,dp(12),0,dp(12));box.addView(detail);
        }
        for(int i=0;i<choices.length;i++){
            int index=i;
            Button choice=new Button(this);
            boolean active=fromRight&&i==activeChoice;
            buttonStyle(choice,active?orange:paper,active?Color.BLACK:ink);choice.setText(choices[i]);
            LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(-1,dp(52));line.topMargin=dp(8);box.addView(choice,line);choice.setOnClickListener(v->{dialog.dismiss();select.accept(index);});
        }
        ScrollView scroll=new ScrollView(this);
        scroll.addView(box);scroll.setBackgroundColor(surface);
        dialog.setContentView(scroll);
        Window window=dialog.getWindow();
        window.setBackgroundDrawableResource(android.R.color.transparent);
        window.setGravity(fromRight?Gravity.RIGHT:Gravity.TOP);
        window.setWindowAnimations(0);
        window.setLayout(fromRight?Math.round(stage.getWidth()*310f/390):-1,fromRight?-1:-2);
        dialog.show();
        scroll.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener(){
            public boolean onPreDraw(){
                scroll.getViewTreeObserver().removeOnPreDrawListener(this);
                if(fromRight)scroll.setTranslationX(scroll.getWidth());else scroll.setTranslationY(-scroll.getHeight());
                scroll.animate().translationX(0).translationY(0).setDuration(240).setInterpolator(easeOut).start();
                return true;
            }
        });
    }
    void screen(String title){
        generation++;
        backAction=null;
        currentTitle=title;
        palette(prefs.getBoolean("dark",false));
        shell=new LinearLayout(this);shell.setOrientation(1);shell.setBackgroundColor(paper);
        shell.setPadding(dp(20),dp(8),dp(20),dp(8));
        shell.setTransitionGroup(false);
        installScreen();
        header=new LinearLayout(this);header.setTransitionName("header");header.setGravity(Gravity.CENTER);shell.addView(header);
        TextView brand=new TextView(this);brand.setTransitionName("brand");brand.setText("SCAN & PLAN");brand.setLetterSpacing(.18f);brand.setTextSize(11);brand.setTextColor(ink);brand.setGravity(Gravity.CENTER);
        brand.setTypeface(mono);
        if(!refresh.isEmpty() && !title.equals("Гардероб") && !title.equals("Профиль") && !title.equals("Мои образы"))chip(header,"Назад",false,this::onBackPressed);
        header.addView(brand,new LinearLayout.LayoutParams(0,dp(44),1));
        chip(header,dark?"Светлая":"Тёмная",false,()->{theme(!dark);});
        ScrollView scroll=new ScrollView(this);shell.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        page=new LinearLayout(this);page.setOrientation(1);page.setPadding(0,dp(14),0,dp(12));scroll.addView(page);
        TextView h=text(title);h.setTextSize(29);h.setTypeface(Typeface.create(sans,700,false));status=text("");
        footer=new LinearLayout(this);footer.setTransitionName("navigation");shell.addView(footer);
    }
    TextView text(String value){TextView v=new TextView(this);v.setTypeface(sans);v.setTextColor(ink);v.setText(value);page.addView(v);return v;}
    EditText field(String hint,String value){EditText e=new EditText(this);e.setSingleLine();e.setTextColor(ink);e.setHintTextColor(dark?0xffbbbbbb:0xff666660);e.setBackground(pill(surface,14));e.setPadding(dp(14),dp(8),dp(14),dp(8));e.setHint(hint);e.setText(value);page.addView(e);return e;}
    Button chip(LinearLayout parent,String label,boolean active,Runnable action){
        Button b=new Button(this);b.setBackgroundTintList(null);b.setStateListAnimator(null);b.setTypeface(sans);b.setAllCaps(false);b.setTextSize(12);b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(8),0,dp(8),0);b.setTextColor(active?paper:ink);b.setBackground(pill(active?ink:surface,24));b.setText(label);b.setTransitionName((parent==header?"header":parent==footer?"tab":"chip")+label);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(parent==header?-2:0,dp(42),parent==header?0:1);lp.setMargins(dp(2),dp(3),dp(2),dp(3));parent.addView(b,lp);b.setOnClickListener(v->action.run());return b;
    }
    Button btn(String label,Runnable action){Button b=new Button(this);b.setBackgroundTintList(null);b.setStateListAnimator(null);b.setTypeface(sans);b.setAllCaps(false);b.setText(label);b.setTextColor(0xff171713);b.setBackground(pill(orange,28));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(54));lp.topMargin=dp(8);page.addView(b,lp);b.setOnClickListener(v->action.run());return b;}
    Button categoryField(int initial){
        Button button=new Button(this);
        buttonStyle(button,surface,ink);int index=Math.max(0,initial);
        button.setTag(index);button.setText("Категория · "+labels[index]);page.addView(button,-1,dp(50));
        button.setOnClickListener(v->panel("Категория вещи",true,null,labels,(Integer)button.getTag(),selected->{
            button.setTag(selected);button.setText("Категория · "+labels[selected]);
        }));
        return button;
    }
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
    void profileLink(String label,Runnable open){
        Button b=btn(label+"     ›",open);
        buttonStyle(b,surface,ink);b.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
        b.setPadding(dp(18),0,dp(18),0);
    }
    void profile(){
        screen("Профиль");tabs("profile");TextView mark=text("М");mark.setTextSize(70);text("Мой гардероб").setTextSize(26);text("SCAN & PLAN / ЛИЧНАЯ КОЛЛЕКЦИЯ").setTypeface(mono);
        profileLink("Настройки",this::settings);
        profileLink("Мои образы",this::looks);profileLink("Добавить вещь",()->itemForm(null));
        btn("Выйти",()->job(()->{json("POST","/auth/logout",obj("refresh_token",refresh),false);clear();picks.clear();runOnUiThread(this::login);}));
    }
    void settings(){screen("Настройки");text("ОФОРМЛЕНИЕ").setTypeface(mono);btn("Светлая / CMF",()->theme(false));btn("Тёмная / Nothing",()->theme(true));}
    void palette(boolean enabled){
        dark=enabled;
        ink=dark?0xfff4f4ef:0xff171717;
        surface=dark?0xff222222:0xfff5f5f0;
        paper=dark?0xff101010:0xffeaeae6;
        orange=dark?0xffe9473f:0xffff5c00;
        getWindow().setStatusBarColor(paper);getWindow().setNavigationBarColor(paper);
        getWindow().getDecorView().setSystemUiVisibility(dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }
    void theme(boolean enabled){
        if(enabled==dark)return;
        int[] old={ink,surface,paper,orange};
        Bitmap previous=Bitmap.createBitmap(shell.getWidth(),shell.getHeight(),Bitmap.Config.ARGB_8888);
        shell.draw(new Canvas(previous));
        prefs.edit().putBoolean("dark",enabled).apply();
        palette(enabled);
        recolor(shell,old,new int[]{ink,surface,paper,orange});
        ImageView cover=new ImageView(this);
        cover.setScaleType(ImageView.ScaleType.FIT_XY);
        cover.setImageBitmap(previous);
        stage.addView(cover,-1,-1);
        cover.animate().alpha(0).setDuration(250).setInterpolator(easeBoth).withEndAction(()->stage.removeView(cover)).start();
    }
    void recolor(View v,int[] old,int[] colors){
        android.graphics.drawable.Drawable background=v.getBackground();
        if(background instanceof android.graphics.drawable.ColorDrawable){
            int c=((android.graphics.drawable.ColorDrawable)background).getColor();
            for(int i=0;i<old.length;i++)if(c==old[i])v.setBackgroundColor(colors[i]);
        }else if(background instanceof android.graphics.drawable.GradientDrawable){
            android.graphics.drawable.GradientDrawable shape=(android.graphics.drawable.GradientDrawable)background;
            if(shape.getColor()!=null){
                int c=shape.getColor().getDefaultColor();
                for(int i=0;i<old.length;i++)if(c==old[i])shape.setColor(colors[i]);
            }
        }
        if(v instanceof TextView){
            TextView t=(TextView)v;int c=t.getCurrentTextColor();
            for(int i=0;i<old.length;i++)if(c==old[i])t.setTextColor(colors[i]);
            if(v.getParent()==header&&t instanceof Button&&!t.getText().equals("Назад"))t.setText(dark?"Светлая":"Тёмная");
        }
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)recolor(g.getChildAt(i),old,colors);}
    }
    void wardrobe(){
        screen("Гардероб");tabs("ward");
        LinearLayout summary=new LinearLayout(this);summary.setGravity(Gravity.CENTER_VERTICAL);summary.setBackground(pill(surface,18));page.addView(summary);
        TextView count=new TextView(this);count.setTextColor(ink);count.setTextSize(38);count.setPadding(dp(12),0,0,0);summary.setMinimumHeight(dp(76));summary.addView(count);
        TextView caption=new TextView(this);caption.setText("Вещи в гардеробе");caption.setTextColor(ink);caption.setGravity(Gravity.CENTER);summary.addView(caption,new LinearLayout.LayoutParams(0,-2,2));Button scan=chip(summary,"Скан",false,()->itemForm(null));scan.setBackground(pill(orange,24));scan.setTextColor(Color.BLACK);
        LinearLayout filters=new LinearLayout(this);page.addView(filters);
        String[] options={"Все","Верх","Низ"};
        for(int i=0;i<3;i++){final int index=i;chip(filters,options[i],filter==i,()->{filter=index;wardrobe();});}
        chip(filters,"Фильтры",filter>2,()->{String[] all=new String[7];all[0]="Все категории";System.arraycopy(labels,0,all,1,6);panel("Категории",true,"Выбранные вещи сохранятся при фильтрации.",all,k->{filter=k;wardrobe();});});
        LinearLayout grid=new LinearLayout(this);grid.setOrientation(1);page.addView(grid);
        LinearLayout selection=new LinearLayout(this);page.addView(selection);
        TextView total=new TextView(this);total.setTypeface(mono);total.setTextColor(ink);total.setText("ВЫБРАНО  "+picks.size());selection.addView(total,new LinearLayout.LayoutParams(0,dp(42),1));chip(selection,"Сбросить",false,()->{picks.clear();wardrobe();});
        Button create=btn("Собрать образ",()->lookForm(null));
        final int requestGeneration=generation;
        job(()->{JSONArray rows=json("GET","/clothing-items",null,true).getJSONArray("items");runOnUiThread(()->{if(generation!=requestGeneration)return;
            count.setText(String.format(Locale.ROOT,"%02d",rows.length()));LinearLayout row=null;int shown=0;
            for(int i=0;i<rows.length();i++){
                JSONObject item=rows.optJSONObject(i);if(filter>0&&!cats[filter-1].equals(item.optString("category")))continue;
                if(shown++%2==0){row=new LinearLayout(this);grid.addView(row);}
                LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(6),dp(6),dp(6),dp(10));card.setBackground(pill(surface,16));
                LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(3),dp(5),dp(3),dp(5));row.addView(card,lp);
                String id=item.optString("id");FrameLayout tile=new FrameLayout(this);card.addView(tile,-1,dp(190));ImageView img=new ImageView(this);tile.addView(img,-1,-1);loadPicture(img,item);Button pick=new Button(this);pick.setAllCaps(false);pick.setTextSize(12);pick.setBackground(pill(paper,20));pick.setTextColor(ink);markPicked(pick,picks.contains(id));tile.addView(pick,new FrameLayout.LayoutParams(-2,dp(42),Gravity.TOP|Gravity.RIGHT));pick.setOnClickListener(v->{if(!picks.remove(id))picks.add(id);markPicked(pick,picks.contains(id));total.setText("ВЫБРАНО  "+picks.size());create.setText(picks.isEmpty()?"Выберите вещи для образа":"Собрать образ");create.setClickable(!picks.isEmpty());});

                TextView name=new TextView(this);name.setTextColor(ink);name.setText(item.optString("name"));name.setTypeface(sans);name.setTextSize(16);card.addView(name);TextView more=new TextView(this);more.setText("Подробнее о вещи");more.setTypeface(mono);more.setTextSize(10);more.setTextColor(ink);card.addView(more);card.setOnClickListener(v->itemDetail(item));
            }
            if(shown%2==1)row.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
            if(shown==0)text("Вещей пока нет");
            total.setText("ВЫБРАНО  "+picks.size());create.setText(picks.isEmpty()?"Выберите вещи для образа":"Собрать образ");create.setClickable(!picks.isEmpty());
        });});
    }
    void picture(JSONObject r){ImageView v=new ImageView(this);v.setContentDescription(r.optString("name"));v.setBackgroundColor(Color.WHITE);page.addView(v,-1,dp(135));loadPicture(v,r);}
    void loadPicture(ImageView v,JSONObject r){int gen=generation;worker.execute(()->{if(gen!=generation)return;try{byte[] b=request("GET","/clothing-items/"+r.getString("id")+"/image",null,null,true,true);Bitmap bmp=BitmapFactory.decodeByteArray(b,0,b.length);runOnUiThread(()->{if(gen==generation)v.setImageBitmap(bmp);});}catch(Exception e){runOnUiThread(()->{if(gen==generation)status.setText("Не удалось загрузить фото");});}});}
    void confirm(String title,Runnable yes){panel(title,false,title.contains("образ")?"Образ исчезнет из коллекции. Вещи останутся в гардеробе.":null,new String[]{"Удалить","Оставить"},i->{if(i==0)yes.run();});}
    void itemDetail(JSONObject item){
        screen("Вещь");backAction=this::wardrobe;picture(item);
        text(item.optString("name")).setTextSize(26);
        int category=Arrays.asList(cats).indexOf(item.optString("category"));
        if(category>=0)text(labels[category].toUpperCase(Locale.ROOT)).setTypeface(mono);
        String id=item.optString("id");
        btn(picks.contains(id)?"Убрать из выбора":"Выбрать для образа",()->{
            if(!picks.remove(id))picks.add(id);
            itemDetail(item);
        });
        btn("Редактировать",()->itemForm(item));btn("Вернуться в гардероб",this::wardrobe);
    }
    void gallery(){
        Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("image/*");startActivityForResult(intent,1);
    }
    void takePhoto(){
        try{
            ContentValues values=new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME,"ScanPlan-"+System.currentTimeMillis()+".jpg");
            values.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
            camera=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);
            Intent intent=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
            intent.putExtra(MediaStore.EXTRA_OUTPUT,camera);
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION|Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivityForResult(intent,2);
        }catch(Exception e){
            screen("Нет доступа к камере");text("!").setTextSize(84);
            text("Проверьте доступ к камере или выберите готовую фотографию.");
            btn("Повторить",this::takePhoto);btn("Выбрать из галереи",this::gallery);
            btn("Вернуться в гардероб",this::wardrobe);
        }
    }
    void itemForm(JSONObject item){
        if(item==null){
            screen("Сканирование");selectedPhoto=null;
            text("Поместите вещь в кадр").setTextSize(24);
            ImageView example=new ImageView(this);
            try(InputStream asset=getAssets().open("scan-example.webp")){
                example.setImageBitmap(BitmapFactory.decodeStream(asset));
            }catch(IOException error){status.setText("Пример фото недоступен");}
            example.setContentDescription("Пример фотографии для сканирования");
            example.setScaleType(ImageView.ScaleType.CENTER_CROP);
            example.setBackground(pill(surface,20));example.setClipToOutline(true);
            page.addView(example,-1,dp(360));
            text("Сфотографируйте свою вещь или выберите снимок из галереи.");
            btn("Снять вещь",this::takePhoto);btn("Выбрать из галереи",this::gallery);
            return;
        }
        screen("Редактировать вещь");backAction=()->itemDetail(item);
        picture(item);EditText name=field("Название",item.optString("name"));
        Button category=categoryField(Arrays.asList(cats).indexOf(item.optString("category")));
        btn("Сохранить",()->{
            String value=name.getText().toString().trim(),cat=cats[(Integer)category.getTag()];
            job(()->{json("PATCH","/clothing-items/"+item.getString("id"),obj("name",value,"category",cat),true);runOnUiThread(this::wardrobe);});
        });
        btn("Удалить вещь",()->confirm("Удалить вещь?",()->job(()->{
            String id=item.getString("id");json("DELETE","/clothing-items/"+id,null,true);
            runOnUiThread(()->{picks.remove(id);wardrobe();});
        })));
    }
    protected void onActivityResult(int req,int res,Intent data){
        super.onActivityResult(req,res,data);
        if(res!=RESULT_OK || (req!=1 && req!=2)) return;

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
            new AlertDialog.Builder(this,dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert).setTitle("Обведите вещь пальцем").setView(crop)
                .setNegativeButton("Отмена",null)
                .setNeutralButton("Всё фото",(d,w)->selectPhoto(bitmap))
                .setPositiveButton("Применить",(d,w)->selectPhoto(crop.result())).show();
        } catch(Exception e){status.setText("Фото не читается");}
    }
    void selectPhoto(Bitmap bitmap){
        reviewPhoto(bitmap,"",0);
    }
    void reviewPhoto(Bitmap bitmap,String initial,int selected){
        screen("Проверьте вещь");selectedPhoto=bitmap;
        preview=new ImageView(this);preview.setImageBitmap(bitmap);page.addView(preview,-1,dp(270));
        EditText name=field("Название вещи",initial);Button category=categoryField(selected);
        btn("Добавить в гардероб",()->{
            String value=name.getText().toString().trim();int index=(Integer)category.getTag();
            if(value.isEmpty()){name.setError("Введите название");return;}
            processPhoto(bitmap,value,index);
        });
        btn("Переснять",this::takePhoto);
    }
    void processPhoto(Bitmap bitmap,String name,int index){
        screen("Обрабатываем фото");int gen=generation;
        ProgressBar progress=new ProgressBar(this);page.addView(progress,-1,dp(90));
        text("Убираем фон и готовим вещь");
        backAction=this::wardrobe;
        btn("Вернуться в гардероб",this::wardrobe);
        worker.execute(()->{
            try{
                JSONObject item=upload(bitmap,name,cats[index]);
                runOnUiThread(()->{
                    if(gen!=generation){if(currentTitle.equals("Гардероб"))wardrobe();return;}
                    dissolveNext=true;screen("Вещь добавлена");text("+1").setTextSize(72);picture(item);
                    text(name+" уже в гардеробе").setTextSize(24);text("Теперь её можно выбрать для образа.");
                    btn("Открыть гардероб",this::wardrobe);
                });
            }catch(Exception error){runOnUiThread(()->{
                if(gen!=generation)return;
                reviewPhoto(bitmap,name,index);status.setText(error.getMessage());
            });}
        });
    }
    JSONObject upload(Bitmap bitmap,String name,String cat)throws Exception{

        ByteArrayOutputStream jpeg=new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG,94,jpeg);
        byte[] img=jpeg.toByteArray();
        String b="Scan"+UUID.randomUUID();ByteArrayOutputStream out=new ByteArrayOutputStream();String head="--"+b+"\r\nContent-Disposition: form-data; name=\"name\"\r\n\r\n"+name+"\r\n--"+b+"\r\nContent-Disposition: form-data; name=\"category\"\r\n\r\n"+cat+"\r\n--"+b+"\r\nContent-Disposition: form-data; name=\"photo\"; filename=\"item.jpg\"\r\nContent-Type: application/octet-stream\r\n\r\n";out.write(head.getBytes("UTF-8"));out.write(img);out.write(("\r\n--"+b+"--\r\n").getBytes("UTF-8"));return new JSONObject(new String(request("POST","/clothing-items","multipart/form-data; boundary="+b,out.toByteArray(),true,true),"UTF-8"));}
    void looks(){looks(null);}
    void looks(String savedName){
        screen("Мои образы");
        tabs("looks");
        if(savedName!=null){text("Образ сохранён").setTypeface(mono);text(savedName).setTextSize(24);}
        btn("Собрать образ",()->{picks.clear();lookForm(null);});
        final int requestGeneration=generation;
        job(()->{
            JSONArray rows=json("GET","/outfits",null,true).getJSONArray("items");
            runOnUiThread(()->{
                if(requestGeneration!=generation)return;
                if(rows.length()==0){text("Пока ни одного образа").setTextSize(24);text("Выберите вещи в гардеробе и сохраните первое сочетание.");btn("Перейти в гардероб",this::wardrobe);}
                if(rows.length()>0){
                    HorizontalScrollView carousel=new HorizontalScrollView(this);
                    carousel.setHorizontalScrollBarEnabled(false);
                    LinearLayout cards=new LinearLayout(this);
                    carousel.addView(cards);page.addView(carousel);
                    for(int i=0;i<rows.length();i++)outfitCard(cards,rows.optJSONObject(i));
                }
            });
        });
    }
    void outfitCard(LinearLayout cards,JSONObject outfit){
        LinearLayout card=new LinearLayout(this);
        card.setOrientation(1);
        card.setBackground(pill(surface,18));
        card.setClipToOutline(true);
        int width=getResources().getDisplayMetrics().widthPixels-dp(68);
        LinearLayout.LayoutParams bounds=new LinearLayout.LayoutParams(width,-2);bounds.rightMargin=dp(12);
        bounds.topMargin=dp(12);
        cards.addView(card,bounds);
        Board preview=new Board(this,outfit,false);
        card.addView(preview,-1,dp(380));
        JSONArray items=outfit.optJSONArray("items");
        for(int i=0;i<items.length();i++)preview.addItem(items.optJSONObject(i));
        TextView label=new TextView(this);
        label.setText(outfit.optString("name"));
        label.setTextSize(20);
        label.setTextColor(ink);
        label.setPadding(dp(16),dp(12),dp(16),dp(12));
        card.addView(label);
        card.setOnClickListener(v->showLook(outfit));
    }
    void renameOutfit(JSONObject outfit){
        EditText input=new EditText(this);
        input.setSingleLine(true);
        input.setText(outfit.optString("name"));
        input.selectAll();
        AlertDialog dialog=new AlertDialog.Builder(this,dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert).setTitle("Название образа").setView(input)
            .setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();
        dialog.setOnShowListener(ignored->{
            android.view.View decor=dialog.getWindow().getDecorView();
            decor.post(()->{decor.setTranslationY(-decor.getHeight());decor.animate().translationY(0).setDuration(240).setInterpolator(easeOut).start();});
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
                String name=input.getText().toString().trim();
                if(name.isEmpty()){input.setError("Введите название");return;}
                dialog.dismiss();
                job(()->{
                    JSONArray items=outfit.getJSONArray("items"),ids=new JSONArray();
                    for(int i=0;i<items.length();i++)ids.put(items.getJSONObject(i).getString("id"));
                    JSONObject body=obj("name",name,"clothing_item_ids",ids);
                    JSONObject updated=json("PATCH","/outfits/"+outfit.getString("id"),body,true);
                    runOnUiThread(()->showLook(updated));
                });
            });
        });
        dialog.getWindow().setGravity(Gravity.TOP);
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        input.requestFocus();dialog.show();
    }
    void showLook(JSONObject r){screen("Сохранённый образ");text(r.optString("name")).setTextSize(26);backAction=this::looks;Board board=new Board(this,r,false);page.addView(board,-1,dp(380));JSONArray list=r.optJSONArray("items");for(int i=0;i<list.length();i++)board.addItem(list.optJSONObject(i));text("СОСТАВ ОБРАЗА").setTypeface(mono);for(int i=0;i<list.length();i++)text(list.optJSONObject(i).optString("name"));btn("Изменить название",()->renameOutfit(r));btn("Изменить состав",()->lookForm(r));btn("Удалить образ",()->confirm("Удалить образ?",()->job(()->{json("DELETE","/outfits/"+r.getString("id"),null,true);runOnUiThread(this::looks);})));btn("Назад",this::looks);}
    void lookForm(JSONObject existing){
        screen(existing==null?"Новый образ":"Изменить образ");
        EditText name=field("Название образа",existing==null?"":existing.optString("name"));
        Board board=new Board(this,existing,true);
        page.addView(board,-1,dp(380));
        text("СОСТАВ ОБРАЗА").setTypeface(mono);
        TextView composition=text("");
        LinkedHashMap<String,JSONObject> chosen=new LinkedHashMap<>();
        Runnable summarize=()->{
            ArrayList<String> names=new ArrayList<>();
            for(JSONObject item:chosen.values())names.add(item.optString("name"));
            composition.setText(names.isEmpty()?"Выберите вещи из гардероба":String.join(" · ",names));
        };
        if(existing!=null){
            JSONArray items=existing.optJSONArray("items");
            for(int i=0;i<items.length();i++){
                JSONObject item=items.optJSONObject(i);
                chosen.put(item.optString("id"),item);board.addItem(item);
            }
        }
        summarize.run();
        int gen=generation;
        backAction=()->new AlertDialog.Builder(this,dark?android.R.style.Theme_Material_Dialog_Alert:android.R.style.Theme_Material_Light_Dialog_Alert).setMessage("Выйти из редактора без сохранения?")
            .setNegativeButton("Продолжить редактирование",null)
            .setPositiveButton("Выйти",(d,w)->looks()).show();
        job(()->{
            JSONArray wardrobeItems=json("GET","/clothing-items",null,true).getJSONArray("items");
            runOnUiThread(()->{
                if(gen!=generation)return;
                if(existing==null)for(int i=0;i<wardrobeItems.length();i++){
                    JSONObject item=wardrobeItems.optJSONObject(i);String id=item.optString("id");
                    if(picks.contains(id)){chosen.put(id,item);board.addItem(item);}
                }
                summarize.run();
                btn("Изменить состав",()->chooseItems(wardrobeItems,chosen,board,summarize));
                btn("Сохранить образ",()->{
                    String title=name.getText().toString().trim();
                    if(title.isEmpty()){name.setError("Введите название");return;}
                    if(chosen.isEmpty()){status.setText("Выберите хотя бы одну вещь");return;}
                    try{
                        JSONObject data=obj("name",title,"clothing_item_ids",new JSONArray(chosen.keySet()),"layout",board.snapshot());
                        job(()->{
                            json(existing==null?"POST":"PATCH",existing==null?"/outfits":"/outfits/"+existing.getString("id"),data,true);
                            runOnUiThread(()->{picks.clear();looks(title);});
                        });
                    }catch(JSONException error){status.setText(error.getMessage());}
                });
            });
        });
    }
    void chooseItems(JSONArray items,LinkedHashMap<String,JSONObject> chosen,Board board,Runnable summarize){
        Dialog dialog=new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll=new ScrollView(this);
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(20),dp(20),dp(20),dp(20));
        box.setBackgroundColor(surface);scroll.setBackgroundColor(surface);scroll.addView(box);
        TextView title=new TextView(this);title.setTypeface(sans);title.setTextColor(ink);title.setTextSize(24);
        title.setText(items.length()==0?"Гардероб пока пуст":"Выберите вещи");box.addView(title);
        for(int i=0;i<items.length();i++){
            JSONObject item=items.optJSONObject(i);String id=item.optString("id");
            LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);box.addView(row);
            ImageView image=new ImageView(this);row.addView(image,dp(64),dp(76));loadPicture(image,item);
            Button button=new Button(this);row.addView(button,new LinearLayout.LayoutParams(0,dp(50),1));
            Runnable style=()->{
                boolean picked=chosen.containsKey(id);
                buttonStyle(button,picked?orange:paper,picked?Color.BLACK:ink);
                button.setText((picked?"✓  ":"")+item.optString("name"));button.setSelected(picked);
            };
            style.run();
            button.setOnClickListener(v->{
                if(chosen.remove(id)!=null)board.removeItem(id);
                else{chosen.put(id,item);board.addItem(item);}
                style.run();summarize.run();
            });
        }
        Button done=new Button(this);buttonStyle(done,ink,paper);done.setText("Готово");
        box.addView(done);done.setOnClickListener(v->dialog.dismiss());
        dialog.setContentView(scroll);
        Window window=dialog.getWindow();window.setBackgroundDrawableResource(android.R.color.transparent);
        window.setGravity(Gravity.RIGHT);window.setWindowAnimations(0);
        window.setLayout(Math.round(stage.getWidth()*310f/390),-1);
        dialog.show();scroll.setTranslationX(stage.getWidth());scroll.animate().translationX(0).setDuration(240).setInterpolator(easeOut).start();
    }
}
