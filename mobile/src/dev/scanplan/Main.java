package dev.scanplan;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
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
    int generation=0;
    @Override public void onCreate(Bundle b){
        super.onCreate(b);sans=Typeface.create(Typeface.createFromAsset(getAssets(),"fonts/Manrope.ttf"),500,false);mono=Typeface.createFromAsset(getAssets(),"fonts/PlexMono.ttf");prefs=getSharedPreferences("account",0);
        server="https://ubuntu.tailb1c6fc.ts.net";refresh=prefs.getString("refresh","");
        if(refresh.isEmpty())login();else looks();
    }
    int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    LinearLayout shell, header, footer;
    String currentTitle="";
    Runnable backAction;
    @Override public void onBackPressed(){
        if(backAction!=null){backAction.run();return;}
        if(refresh.isEmpty() || currentTitle.equals("Мои образы")){super.onBackPressed();return;}
        if(currentTitle.equals("Настройки"))profile();
        else if(currentTitle.equals("Новый образ") || currentTitle.equals("Изменить образ") || currentTitle.equals("Сохранённый образ"))looks();
        else looks();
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
        panel(title,fromRight,message,choices,fromRight?0:-1,select);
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
        if(!refresh.isEmpty() && !title.equals("Мои образы") && !title.equals("Профиль"))chip(header,"Назад",false,this::onBackPressed);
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
        for(boolean reg:new boolean[]{false,true})btn(reg?"Создать аккаунт":"Войти",()->{String e=email.getText().toString().trim(),p=pw.getText().toString();job(()->{JSONObject data=obj("email",e,"password",p);if(reg)json("POST","/auth/register",data,false);tokens(json("POST","/auth/login",data,false));runOnUiThread(this::looks);});});
    }
    void tabs(String current){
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
        profileLink("Мои образы",this::looks);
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
    void loadPicture(ImageView v,JSONObject r){int gen=generation;worker.execute(()->{if(gen!=generation)return;try{byte[] b=request("GET","/clothing-items/"+r.getString("id")+"/image",null,null,true,true);Bitmap bmp=BitmapFactory.decodeByteArray(b,0,b.length);runOnUiThread(()->{if(gen==generation)v.setImageBitmap(bmp);});}catch(Exception e){runOnUiThread(()->{if(gen==generation)status.setText("Не удалось загрузить фото");});}});}
    void confirm(String title,Runnable yes){panel(title,false,title.contains("образ")?"Образ исчезнет из коллекции. Вещи останутся в гардеробе.":null,new String[]{"Удалить","Оставить"},i->{if(i==0)yes.run();});}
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
                if(rows.length()==0){text("Пока ни одного образа").setTextSize(24);text("Выберите вещи и сохраните первое сочетание.");}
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
