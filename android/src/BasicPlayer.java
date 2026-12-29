package study.tingdu.reader;

import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.File;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Locale;

/** Native course browser for devices with no working system WebView. Uses the regular data store. */
final class BasicPlayer {
    final boolean dark;
    final int textColor,secondary,surface,base;
    EditText draftInput;
    final MainActivity activity;
    final Core core;
    final JSONArray rows,groups;
    final Handler main=new Handler(Looper.getMainLooper());
    final LinearLayout body;
    final ScrollView scroll;
    final ArrayList<Integer> matches=new ArrayList<>();
    final String[] terms;
    JSONObject state;
    TextView index,en,cn,hint;
    Button star,learned,prev,next,playButton,fastButton,slowButton,sentencePicker;
    boolean slowVoice;
    String page="practice";
    int generation=0,here=0,group=0;
    boolean favorites=false;
    MediaPlayer player;
    boolean closed;

    BasicPlayer(MainActivity a,Core c)throws Exception{
        activity=a;core=c;
        dark=a.darkTheme();
        textColor=dark?0xffededed:0xff252525;
        secondary=dark?0xffb7b7b7:0xff565654;
        surface=dark?0xff2c2c2c:0xfff0f0ef;
        base=dark?0xff191919:Color.WHITE;
        try(InputStream input=c.context.getAssets().open("site/course.json")){
            JSONObject book=new JSONObject(new String(Core.bytes(input,3000000),Core.utf));
            rows=book.getJSONArray("rows");groups=book.getJSONArray("groups");
        }
        terms=new String[rows.length()];
        for(int i=0;i<terms.length;i++)terms[i]=normalize(rows.getJSONArray(i).join(" ")+" "+groups.getJSONArray(i/25).getString(0));
        state=c.state(null);
        LinearLayout root=column();root.setBackgroundColor(base);root.setPadding(dp(13),dp(12),dp(13),dp(6));
        LinearLayout head=row(root);
        TextView title=label(head,"听读  ·  基础模式",18,textColor,true);
        title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        button(head,"设置",false,this::settings);
        scroll=new ScrollView(a);scroll.setFillViewport(false);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));body=column();scroll.addView(body);
        LinearLayout dock=row(root);
        button(dock,"练习",true,()->{favorites=false;openCourse();});
        button(dock,"收藏",true,()->{favorites=true;openCourse();});
        button(dock,"朗读",true,this::editor);
        button(dock,"作品",true,this::works);
        root.setFocusableInTouchMode(true);
        root.requestFocus();
        a.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE |
            android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        a.setContentView(root);
        if(android.os.Build.VERSION.SDK_INT>=35)root.setOnApplyWindowInsetsListener((v,i)->{
            android.graphics.Insets in=i.getInsets(android.view.WindowInsets.Type.systemBars()|
                android.view.WindowInsets.Type.displayCutout()|android.view.WindowInsets.Type.ime());
            root.setPadding(dp(13)+in.left,dp(12)+in.top,dp(13)+in.right,dp(6)+in.bottom);return i;
        });
        openCourse();
    }

    interface Action {void run() throws Exception;}
    void call(Action action){
        try{action.run();}catch(Exception ex){activity.tip(ex.getMessage()==null?"操作未完成，请重试。":ex.getMessage());}
    }
    int dp(int n){return Math.round(activity.getResources().getDisplayMetrics().density*n);}
    LinearLayout column(){LinearLayout p=new LinearLayout(activity);p.setOrientation(LinearLayout.VERTICAL);return p;}
    LinearLayout row(LinearLayout parent){
        LinearLayout p=new LinearLayout(activity);p.setGravity(Gravity.CENTER_VERTICAL);parent.addView(p,new LinearLayout.LayoutParams(-1,-2));return p;
    }
    GradientDrawable bg(int color){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(19));return d;
    }
    TextView label(LinearLayout parent,String s,int size,int color,boolean bold){
        TextView t=new TextView(activity);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(dp(5),dp(7),dp(5),dp(7));t.setText(s);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);parent.addView(t);return t;
    }
    Button button(LinearLayout parent,String s,boolean grow,Action action){
        Button b=new Button(activity);b.setAllCaps(false);b.setText(s);b.setTextSize(14);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(dp(44));b.setPadding(dp(10),dp(7),dp(10),dp(7));
        b.setTextColor(textColor);b.setBackground(bg(surface));b.setOnClickListener(v->call(action));
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(grow?0:-2,-2,grow?1:0);
        params.setMargins(dp(3),dp(4),dp(3),dp(4));parent.addView(b,params);return b;
    }
    void reset(String name){
        generation++;page=name;stop();body.removeAllViews();scroll.scrollTo(0,0);
    }
    boolean flag(String type,int i){
        JSONArray a=state.optJSONArray(type+":b"+(i+1));
        return a!=null&&a.optBoolean(1);
    }
    void set(String k,Object val)throws Exception{
        state=core.state(new JSONObject().put(k,new JSONArray().put(System.currentTimeMillis()).put(val)));
    }
    void stop(){if(player!=null){player.release();player=null;}if(playButton!=null)playButton.setText("▶ 播放");}
    void play(File f,boolean slow)throws Exception{
        stop();
        if(f==null){
            if(matches.isEmpty())return;
            if(!favorites)set("resume","b"+(here+1));
            playButton.setText("■ 停止");
        }
        MediaPlayer m=new MediaPlayer();player=m;
        m.setOnErrorListener((p,a,b)->{if(player==p)stop();activity.tip("音频无法播放。");return true;});
        m.setOnPreparedListener(p->{if(player==p)p.start();});m.setOnCompletionListener(p->{if(player==p)stop();});
        if(f==null)core.courseAudio.configure(m,here*2+(slow?1:0));else m.setDataSource(f.getAbsolutePath());
        m.prepareAsync();
    }
    static String normalize(String v){return v.toLowerCase(Locale.ROOT).replace('‿',' ').replace("’","").replace("'","").trim();}
    void openCourse()throws Exception{
        reset("practice");state=core.state(null);
        if(!favorites){
            JSONArray saved=state.optJSONArray("resume");
            if(saved!=null&&saved.optString(1).matches("b[0-9]{1,4}"))
                here=Math.max(0,Math.min(rows.length()-1,Integer.parseInt(saved.optString(1).substring(1))-1));
        }
        group=favorites?0:here/25+1;
        LinearLayout title=row(body);title.setPadding(0,dp(6),0,dp(10));
        index=label(title,"",17,textColor,true);
        index.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        Button picker=button(title,"切换练习组",false,()->{});
        picker.setOnClickListener(v->call(()->{
            stop();
            AlertDialog dialog=new AlertDialog.Builder(activity).create();
            LinearLayout outer=column();outer.setPadding(dp(12),dp(12),dp(12),dp(12));
            label(outer,"选择练习组",20,textColor,true);
            EditText filter=new EditText(activity);filter.setHint("搜组名或组号");filter.setSingleLine(true);
            outer.addView(filter);
            ScrollView area=new ScrollView(activity);LinearLayout choices=column();area.addView(choices);
            outer.addView(area,new LinearLayout.LayoutParams(-1,0,1));
            for(int j=0;j<=groups.length();j++){
                final int id=j;
                String name=id==0?"全部 1000 句":String.format(Locale.ROOT,"%02d   %s",id,groups.getJSONArray(id-1).getString(0));
                int count=0;
                if(j>0)for(int k=(j-1)*25;k<25*j;k++)if(flag("done",k))count++;
                Button option=button(choices,name+(id>0?"     "+count+"/25":""),false,()->{
                    dialog.dismiss();group=id;here=id==0?0:(id-1)*25;refresh(false);
                    if(!favorites)set("resume","b"+(here+1));
                });
                option.setTag(name);option.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
                option.getLayoutParams().width=-1;
                option.setBackground(bg(j==group?textColor:base));option.setTextColor(j==group?base:textColor);
            }
            TextView empty=label(outer,"没有匹配的练习组，请试试组号或组名。",14,secondary,false);
            empty.setVisibility(View.GONE);
            filter.addTextChangedListener(new TextWatcher(){
                public void beforeTextChanged(CharSequence s,int st,int ct,int after){}
                public void onTextChanged(CharSequence s,int st,int before,int ct){}
                public void afterTextChanged(Editable editable){
                    String q=normalize(editable.toString());
                    boolean any=false,numeric=q.matches("[0-9]{1,2}");
                    for(int x=0;x<choices.getChildCount();x++){
                       View v=choices.getChildAt(x);
                       boolean show=numeric?x==Integer.parseInt(q):normalize(v.getTag().toString()).contains(q);
                       any|=show;v.setVisibility(show?View.VISIBLE:View.GONE);
                    }
                    area.scrollTo(0,0);empty.setVisibility(any?View.GONE:View.VISIBLE);
                }
            });
            button(row(outer),"关闭",true,dialog::dismiss);
            outer.setFocusableInTouchMode(true);outer.requestFocus();
            dialog.setView(outer);dialog.show();
            area.post(()->area.scrollTo(0,Math.max(0,choices.getChildAt(group).getTop()-dp(55))));
            dialog.getWindow().setLayout((int)(activity.getResources().getDisplayMetrics().widthPixels*.93),(int)(activity.getResources().getDisplayMetrics().heightPixels*.78));
        }));
        LinearLayout box=column();
        box.setPadding(dp(12),dp(12),dp(12),dp(12));box.setBackground(bg(base));body.addView(box);
        LinearLayout tools=row(box);
        sentencePicker=button(tools,"选短句",true,this::pickSentence);
        sentencePicker.setTextColor(textColor);sentencePicker.setBackground(bg(surface));
        star=button(tools,"☆ 收藏",false,()->{set("fav:b"+(here+1),!flag("fav",here));refresh(true);});
        star.setBackground(bg(base));star.setTextColor(textColor);
        en=label(box,"",32,textColor,true);en.setGravity(Gravity.CENTER);en.setTypeface(Typeface.SANS_SERIF,Typeface.BOLD);
        en.setPadding(dp(5),dp(32),dp(5),dp(5));
        cn=label(box,"",17,secondary,false);cn.setGravity(Gravity.CENTER);
        cn.setPadding(dp(5),dp(6),dp(5),dp(25));
        LinearLayout steps=row(box);
        prev=button(steps,"上一句",true,()->step(-1));
        playButton=button(steps,"▶ 播放",true,()->{
            if(player!=null)stop();else play(null,slowVoice);
        });
        playButton.setBackground(bg(textColor));playButton.setTextColor(base);playButton.setTextSize(16);playButton.setTypeface(Typeface.DEFAULT_BOLD);
        next=button(steps,"下一句",true,()->step(1));
        for(Button b:new Button[]{prev,next,playButton})b.setPadding(dp(2),dp(7),dp(2),dp(7));
        for(Button b:new Button[]{prev,next}){
            b.setBackground(bg(base));b.setTextColor(textColor);
        }
        LinearLayout voices=row(body);
        voices.setPadding(0,dp(8),0,dp(6));
        fastButton=button(voices,"快女声",true,()->{slowVoice=false;paint();play(null,false);});
        slowButton=button(voices,"慢男声",true,()->{slowVoice=true;paint();play(null,true);});
        LinearLayout note=row(body);
        TextView heading=label(note,"听辨提示",16,textColor,true);
        heading.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        learned=button(note,"标为掌握",false,()->{set("done:b"+(here+1),!flag("done",here));refresh(true);});
        hint=label(body,"",15,secondary,false);
        refresh(true);
    }
    void pickSentence()throws Exception{
        stop();
        AlertDialog dialog=new AlertDialog.Builder(activity).create();
        LinearLayout panel=column();panel.setPadding(dp(14),dp(12),dp(14),dp(10));
        label(panel,"选择短句",20,textColor,true);
        EditText input=new EditText(activity);input.setSingleLine(true);
        input.setHint(favorites?"在收藏中搜索":"搜全部短句、中文或编号");input.setTextSize(15);
        panel.addView(input);
        ListView list=new ListView(activity);
        TextView empty=label(panel,"没有匹配的短句",15,secondary,false);
        panel.addView(list,new LinearLayout.LayoutParams(-1,0,1));list.setEmptyView(empty);
        ArrayList<Integer> hits=new ArrayList<>(matches);
        BaseAdapter adapter=new BaseAdapter(){
            public int getCount(){return hits.size();}
            public Integer getItem(int pos){return hits.get(pos);}
            public long getItemId(int pos){return hits.get(pos);}
            public View getView(int pos,View old,ViewGroup parent){
                TextView v=old instanceof TextView?(TextView)old:new TextView(activity);
                int n=hits.get(pos);
                JSONArray r=rows.optJSONArray(n);
                v.setTextSize(16);v.setPadding(dp(10),dp(13),dp(10),dp(13));
                v.setTextColor(textColor);
                v.setBackground(bg(n==here?surface:base));
                v.setText(String.format(Locale.ROOT,"%03d   %s\n%s",n+1,r.optString(0),r.optString(2)));
                return v;
            }
        };
        list.setAdapter(adapter);list.setSelection(Math.max(0,hits.indexOf(here)-1));
        input.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int ct,int after){}
            public void onTextChanged(CharSequence s,int st,int before,int ct){}
            public void afterTextChanged(Editable v){
                String q=normalize(v.toString());
                int num=q.matches("[0-9]{1,4}")?Integer.parseInt(q):-1;
                hits.clear();
                if(q.isEmpty())hits.addAll(matches);
                else for(int n=0;n<rows.length();n++){
                    if(favorites&&!flag("fav",n))continue;
                    if(num>=0?num==n+1:terms[n].contains(q))hits.add(n);
                }
                adapter.notifyDataSetChanged();list.setSelection(0);
            }
        });
        list.setOnItemClickListener((parent,v,pos,id)->call(()->{
            here=hits.get(pos);if(group>0)group=here/25+1;
            dialog.dismiss();refresh(true);play(null,slowVoice);
        }));
        button(row(panel),"关闭",true,dialog::dismiss);
        panel.setFocusableInTouchMode(true);panel.requestFocus();dialog.setView(panel);dialog.show();
        dialog.getWindow().setLayout((int)(activity.getResources().getDisplayMetrics().widthPixels*.96),
                (int)(activity.getResources().getDisplayMetrics().heightPixels*.8));
    }
    void refresh(boolean keep)throws Exception{
        stop();matches.clear();
        for(int n=0;n<rows.length();n++){
            if(favorites&&!flag("fav",n)||group>0&&n/25!=group-1)continue;
            matches.add(n);
        }
        if(!keep||!matches.contains(here))here=matches.isEmpty()?0:matches.get(0);
        paint();
    }
    void step(int by)throws Exception{
        int pos=matches.indexOf(here)+by;
        if(pos>=0&&pos<matches.size()){here=matches.get(pos);paint();play(null,slowVoice);}
    }
    void paint()throws Exception{
        int i=matches.indexOf(here);
        index.setText(group>0?String.format(Locale.ROOT,"第 %02d 组\n%s",group,groups.getJSONArray(group-1).getString(0)):
            favorites?"全部收藏":"全部练习组");
        sentencePicker.setText("选短句  "+(i+1)+" / "+matches.size());
        prev.setEnabled(i>0);next.setEnabled(i>=0&&i+1<matches.size());
        prev.setAlpha(prev.isEnabled()?1f:.42f);next.setAlpha(next.isEnabled()?1f:.42f);
        for(Button button:new Button[]{star,learned,playButton,fastButton,slowButton})button.setEnabled(i>=0);
        fastButton.setTextColor(!slowVoice?base:textColor);fastButton.setBackground(bg(!slowVoice?textColor:surface));
        slowButton.setTextColor(slowVoice?base:textColor);slowButton.setBackground(bg(slowVoice?textColor:surface));
        if(i<0){
            en.setText("暂无匹配");cn.setText(favorites?"在练习中点星标收藏。":"请更换分组。");
            hint.setText("");star.setText("☆ 收藏");learned.setText("标为掌握");return;
        }
        JSONArray v=rows.getJSONArray(here);
        String k=v.getString(1);
        en.setText(v.getString(0).replace(k.replace('‿',' '),k));cn.setText(v.getString(2));hint.setText(v.getString(3));
        star.setText(flag("fav",here)?"★ 已收藏":"☆ 收藏");learned.setText(flag("done",here)?"已掌握":"标为掌握");
    }

    void editor()throws Exception{
        reset("editor");
        label(body,"粘贴英文朗读",21,textColor,true);
        EditText input=new EditText(activity);draftInput=input;input.setHint("在这里输入英文");input.setMinLines(4);input.setTextSize(16);
        input.setText(Core.from(new File(core.home,"draft.json")).optString("text",""));body.addView(input);
        CheckBox fast=new CheckBox(activity),slow=new CheckBox(activity),video=new CheckBox(activity);
        fast.setText("快女声");slow.setText("慢男声");video.setText("同时生成逐词高亮 MP4");
        fast.setChecked(true);slow.setChecked(true);
        for(CheckBox b:new CheckBox[]{fast,slow,video})body.addView(b);
        button(row(body),"一键生成",true,()->{
            String text=input.getText().toString();
            JSONArray want=new JSONArray();if(fast.isChecked())want.put("fast");if(slow.isChecked())want.put("slow");
            if(want.length()==0){activity.tip("请先选择声音。");return;}
            core.api("draft",new JSONObject().put("text",text));
            core.launch(new JSONObject().put("text",text).put("video",video.isChecked()).put("want",want));
            works();
        });
        label(body,"原文和生成文件保存在“作品”，生成期间请保持应用在前台。",14,secondary,false);
    }
    void works()throws Exception{
        reset("works");
        label(body,"我的作品",21,textColor,true);
        java.util.List<JSONObject> list=core.items();
        if(list.isEmpty())label(body,"在“朗读”里粘贴英文，生成第一篇作品。",15,secondary,false);
        state=core.state(null);
        for(JSONObject m:list){
            String id=m.getString("id");
            JSONArray archived=state.optJSONArray("hide:"+id);
            if(archived!=null&&archived.optBoolean(1))continue;
            label(body,m.getString("title"),17,textColor,true);
            TextView line=label(body,m.optString("message"),14,secondary,false);
            if(Core.active(m)){
                button(row(body),"暂停",true,()->core.api("cancel",new JSONObject().put("id",id)));
                watch(id,line,generation);
            }else if(!"ready".equals(m.optString("status"))){
                button(row(body),"继续生成",true,()->{core.launch(new JSONObject().put("id",id));works();});
            }
            for(String key:new String[]{"fast","slow"}){
                JSONObject c=m.getJSONObject("clips").optJSONObject(key);if(c==null)continue;
                String name=key.equals("fast")?"快女声":"慢男声",f=c.getString("audio");
                String title=m.getString("title").replaceAll("[\\\\/:*?\"<>|]","_")+"-"+name;
                LinearLayout row=row(body);
                button(row,name,true,()->play(new File(core.dir(id),f),false));
                button(row,"保存音频",true,()->activity.new Saver().save("files/"+id+"/"+f,title+f.substring(f.lastIndexOf('.'))));
                if(c.optBoolean("video"))button(row,"保存视频",true,()->activity.new Saver().save("files/"+id+"/"+key+".mp4",title+".mp4"));
            }
            button(row(body),"查看原文",true,()->new AlertDialog.Builder(activity).setMessage(Core.read(new File(core.dir(id),"text.txt"))).setPositiveButton("关闭",null).show());
        }
    }
    void watch(String id,TextView line,int round){
        main.postDelayed(()->call(()->{
            if(closed||generation!=round)return;
            JSONObject m=core.item(id);
            if(!Core.active(m)){works();return;}
            line.setText(m.optInt("progress")+"%   "+m.optString("message"));watch(id,line,round);
        }),1100);
    }
    void refreshTheme(){
        if(closed||dark==activity.darkTheme())return;
        call(()->{
            if("editor".equals(page)&&draftInput!=null){
                JSONObject draft=Core.from(new File(core.home,"draft.json"));
                core.api("draft",draft.put("text",draftInput.getText().toString()));
            }
            activity.recreate();
        });
    }
    void settings()throws Exception{
        stop();
        String version=core.updates.action("status").getString("current");
        AlertDialog sheet=new AlertDialog.Builder(activity).create();
        LinearLayout content=column();content.setPadding(dp(15),dp(15),dp(15),dp(15));
        label(content,"设置",22,textColor,true);
        label(content,"听读  ·  Android 基础模式  ·  v"+version,14,secondary,false);
        button(row(content),"外观  ·  "+(dark?"深色":"浅色"),true,()->{
            new AlertDialog.Builder(activity).setTitle("外观").setItems(new String[]{"深色","浅色","跟随系统"},(d,i)->call(()->{
                JSONArray value=core.state(null).optJSONArray("prefs");
                JSONObject prefs=value==null?null:value.optJSONObject(1);
                if(prefs==null)prefs=new JSONObject();
                set("prefs",prefs.put("theme",new String[]{"dark","light","auto"}[i]));
                sheet.dismiss();refreshTheme();
            })).show();
        });
        button(row(content),"同步学习数据",true,()->{sheet.dismiss();sync();});
        button(row(content),"检查更新",true,()->{sheet.dismiss();updates();});
        button(row(content),"下载源",true,this::showSources);
        button(row(content),"使用说明与备份",true,()->new AlertDialog.Builder(activity)
           .setTitle("使用说明").setMessage("搜索或选择分组后，轻触快女声、慢男声播放。点星标可在收藏页复习。朗读和作品保存在本机，卸载前请先同步或导出。")
           .setPositiveButton("知道了",null).show());
        button(row(content),"关闭",true,sheet::dismiss);
        ScrollView pane=new ScrollView(activity);pane.addView(content);sheet.setView(pane);sheet.show();
    }

    void updates()throws Exception{
        JSONObject spec=core.updates.action("status");
        if(spec.optString("status").matches("idle|current|failed")&&!"download".equals(spec.optString("retry")))
            core.updates.action("check");
        showUpdateWindow();
    }
    private String sourceLabel(String id){
        return "auto".equals(id)?"自动选择":"github".equals(id)?"GitHub 官方源":id;
    }
    private static String units(long n){
        return n<1048576?((n+1023)/1024)+" KB":String.format(Locale.ROOT,"%.1f MB",n/1048576.0);
    }
    private void showUpdateWindow()throws Exception{
        AlertDialog dialog=new AlertDialog.Builder(activity).create();
        LinearLayout pane=column();pane.setPadding(dp(13),dp(11),dp(13),dp(11));
        ScrollView content=new ScrollView(activity);content.addView(pane);dialog.setView(content);
        label(pane,"软件更新",21,textColor,true);
        TextView state=label(pane,"",15,textColor,false);
        ProgressBar bar=new ProgressBar(activity,null,android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);pane.addView(bar);
        TextView speed=label(pane,"",14,textColor,false);
        TextView route=label(pane,"",14,secondary,false);
        Button change=button(row(pane),"选择下载源",true,this::showSources);
        Button start=button(row(pane),"",true,()->{});
        Button export=button(row(pane),"保存 APK",true,()->core.updates.action("export"));
        Button check=button(row(pane),"重新检查",true,()->core.updates.action("check"));
        button(row(pane),"关闭",true,dialog::dismiss);
        dialog.show();
        Runnable poll=new Runnable(){
            public void run(){
                if(closed||!dialog.isShowing())return;
                call(()->{
                    JSONObject v=core.updates.action("status");
                    String s=v.getString("status");
                    boolean down=s.equals("downloading"), checking=s.equals("checking");
                    boolean ready=s.matches("ready|permission|incomplete|saved");
                    boolean busy=s.matches("cancelling|preparing|installing|saving|restoring");
                    long size=v.optLong("size"),received=v.optLong("received"),rate=v.optLong("speed");
                    String latest=v.optString("latest");
                    String txt=checking?(v.optBoolean("probing")?"正在测速…":"正在检查更新…"):
                        s.equals("current")?"已是最新正式版":down?(v.optBoolean("switching")?"正在换源…":"正在下载更新"):
                        s.equals("installing")?"请在系统窗口确认安装":s.equals("installed")?"更新成功":
                        s.equals("permission")?"请允许听读安装应用":s.equals("saved")?"已保存，尚未安装":
                        s.equals("incomplete")?"安装未完成":s.equals("saving")?"正在保存 APK…":
                        s.equals("restoring")?"正在校验已下载的安装包…":ready?"下载完成，尚未安装":s.equals("available")?"找到新版本":s.equals("failed")?"更新未完成":
                        s.equals("cancelling")?"正在保存进度…":s.equals("preparing")?"正在准备安装…":"检查更新";
                    state.setText("听读 "+v.getString("current")+(latest.isEmpty()?"":"  →  "+latest)+"\n"+txt+
                        (v.optString("message").isEmpty()?"":"\n"+v.optString("message"))+
                        (ready&&!s.equals("saved")?"\n若系统提示相同版本，请取消，保存 APK 后用文件管理打开 "+v.optString("filename")+"。":""));
                    bar.setVisibility(down?View.VISIBLE:View.GONE);
                    bar.setProgress((int)(received*100/Math.max(size,1)));
                    speed.setVisibility(size>0&&!ready&&!busy?View.VISIBLE:View.GONE);
                    speed.setText(units(received)+" / "+units(size)+(rate>0?"   "+units(rate)+"/s   剩余约 "+Math.max(1,(size-received)/rate)+" 秒":""));
                    String active=v.optString("connecting");
                    if(active.isEmpty())active=v.optString("using");
                    route.setText("下载源  "+sourceLabel(down&&!active.isEmpty()?active:v.optString("source")));
                    change.setText(down?"切换下载源":"选择下载源");
                    change.setVisibility(!ready&&!busy?View.VISIBLE:View.GONE);
                    route.setVisibility(change.getVisibility());
                    export.setVisibility(ready?View.VISIBLE:View.GONE);
                    check.setVisibility(export.getVisibility());
                    boolean download=s.equals("available")||s.equals("failed")&&"download".equals(v.optString("retry"));
                    String op=checking||down?"cancel":ready?"install":download?"download":"check";
                    start.setVisibility(busy?View.GONE:View.VISIBLE);
                    start.setEnabled(!busy&&!v.optBoolean("testing"));
                    start.setText(down?"暂停下载":checking?"取消检查":s.equals("permission")?"打开系统设置":s.equals("incomplete")?"重试更新至 "+latest:ready?"安装 "+latest:download?(received>0?"继续下载":"下载更新"):"重新检查");
                    start.setOnClickListener(view->call(()->core.updates.action(op)));
                });
                main.postDelayed(this,500);
            }
        };
        poll.run();
    }
    private void showSources()throws Exception{
        AlertDialog dialog=new AlertDialog.Builder(activity).create();
        LinearLayout pane=column();pane.setPadding(dp(14),dp(12),dp(14),dp(10));
        ScrollView container=new ScrollView(activity);container.addView(pane);dialog.setView(container);
        label(pane,"下载源",20,textColor,true);
        label(pane,"点选线路后保留进度。测速只读取公开安装包的少量数据。",13,secondary,false);
        LinearLayout list=column();pane.addView(list);
        Button test=button(row(pane),"测速",true,()->core.updates.action("test"));
        button(row(pane),"返回",true,dialog::dismiss);dialog.show();
        Runnable poll=new Runnable(){
            String last="";
            public void run(){
                if(closed||!dialog.isShowing())return;
                call(()->{
                    JSONObject state=core.updates.action("status");
                    boolean checking=state.getString("status").equals("checking")||state.optBoolean("testing");
                    test.setEnabled(!checking);test.setText(checking?"测速中…":"重新测速");
                    JSONArray ids=state.getJSONArray("sources");
                    String now=ids.toString()+state.getString("source");if(now.equals(last))return;
                    last=now;list.removeAllViews();
                    for(int i=-1;i<ids.length();i++){
                        JSONObject item=i<0?new JSONObject():ids.getJSONObject(i);
                        String id=item.optString("id","auto");
                        boolean selected=state.getString("source").equals(id);
                        String note=item.optLong("speed")>0?"  "+units(item.optLong("speed"))+"/s":item.optString("status").isEmpty()?"":"  暂不可用";
                        Button option=button(row(list),(selected?"✓  ":"")+sourceLabel(id)+note,true,()->{
                            core.updates.action("source",new JSONObject().put("source",id));dialog.dismiss();
                        });
                        if(selected){option.setBackground(bg(textColor));option.setTextColor(base);}
                    }
                });
                main.postDelayed(this,700);
            }
        };
        poll.run();
    }


    void sync()throws Exception{
        EditText address=new EditText(activity);address.setHint("电脑地址和端口");
        address.setText(core.sync.action("pairHosts",new JSONObject()).getJSONArray("hosts").optString(0));
        new AlertDialog.Builder(activity).setTitle("同一 Wi-Fi 同步").setMessage("请先在电脑开启同步。确认六位码一致后，收藏、进度和已完成的作品会在两端合并。")
          .setView(address).setNegativeButton("取消",null).setPositiveButton("连接电脑",(dlg,n)->call(()->{
            core.sync.action("pairStart",new JSONObject().put("host",address.getText().toString().trim()));
            AlertDialog info=new AlertDialog.Builder(activity).setTitle("核对同步码").setMessage("正在连接…")
             .setNegativeButton("取消",(v,k)->call(()->core.sync.action("pairStop",new JSONObject()))).setCancelable(false).show();
            watchPair(info);
          })).show();
    }
    void watchPair(AlertDialog dialog){
        main.postDelayed(()->call(()->{
            if(closed||!dialog.isShowing())return;
            JSONObject r=core.sync.action("pairStatus",new JSONObject());String pin=r.optString("pin","");
            dialog.setMessage((pin.isEmpty()?"":pin+"\n")+r.optString("message",""));
            if(r.optString("status").matches("error|off|done")){
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setText("完成");
                dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(x->dialog.dismiss());
                openCourse();return;
            }
            watchPair(dialog);
        }),700);
    }
    boolean back(){if(!favorites&&page.equals("practice"))return false;favorites=false;call(this::openCourse);return true;}
    void destroy(){closed=true;main.removeCallbacksAndMessages(null);stop();}
}
