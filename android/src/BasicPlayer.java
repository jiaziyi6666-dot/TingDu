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
    static final int NAVY=Color.rgb(16,52,72), GREEN=Color.rgb(0,111,98),
            MUTED=Color.rgb(77,100,105), MINT=Color.rgb(218,243,232), PAPER=Color.rgb(246,248,244);
    final MainActivity activity;
    final Core core;
    final JSONArray rows,groups;
    final Handler main=new Handler(Looper.getMainLooper());
    final LinearLayout body;
    final ScrollView scroll;
    final ArrayList<Integer> matches=new ArrayList<>();
    final String[] terms;
    JSONObject state;
    TextView index,en,cn,hint,info;
    Button star,learned,prev,next;
    EditText search;
    String query="";
    String page="practice";
    int generation=0,here=0,group=0;
    boolean favorites=false;
    MediaPlayer player;
    boolean closed;

    BasicPlayer(MainActivity a,Core c)throws Exception{
        activity=a;core=c;
        try(InputStream input=c.context.getAssets().open("site/course.json")){
            JSONObject book=new JSONObject(new String(Core.bytes(input,3000000),Core.utf));
            rows=book.getJSONArray("rows");groups=book.getJSONArray("groups");
        }
        terms=new String[rows.length()];
        for(int i=0;i<terms.length;i++)terms[i]=normalize(rows.getJSONArray(i).join(" ")+" "+groups.getJSONArray(i/25).getString(0));
        state=c.state(null);
        JSONArray resume=state.optJSONArray("resume");
        if(resume!=null&&resume.optString(1).matches("b[0-9]{1,4}"))
            here=Math.max(0,Math.min(rows.length()-1,Integer.parseInt(resume.optString(1).substring(1))-1));
        LinearLayout root=column();root.setBackgroundColor(PAPER);root.setPadding(dp(13),dp(12),dp(13),dp(6));
        LinearLayout head=row(root);
        TextView title=label(head,"听读  ·  基础模式",18,NAVY,true);
        title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        button(head,"同步",false,this::sync);
        button(head,"更新",false,this::updates);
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
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(12));return d;
    }
    TextView label(LinearLayout parent,String s,int size,int color,boolean bold){
        TextView t=new TextView(activity);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(dp(5),dp(7),dp(5),dp(7));t.setText(s);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);parent.addView(t);return t;
    }
    Button button(LinearLayout parent,String s,boolean grow,Action action){
        Button b=new Button(activity);b.setAllCaps(false);b.setText(s);b.setTextSize(14);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(dp(10),dp(7),dp(10),dp(7));
        b.setTextColor(GREEN);b.setBackground(bg(MINT));b.setOnClickListener(v->call(action));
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
    void stop(){if(player!=null){player.release();player=null;}}
    void play(File f,boolean slow)throws Exception{
        stop();
        if(f==null){
            if(matches.isEmpty())return;
            set("resume","b"+(here+1));
        }
        MediaPlayer m=new MediaPlayer();player=m;
        m.setOnErrorListener((p,a,b)->{if(player==p)stop();activity.tip("音频无法播放。");return true;});
        m.setOnPreparedListener(p->{if(player==p)p.start();});m.setOnCompletionListener(p->{if(player==p)stop();});
        if(f==null)core.courseAudio.configure(m,here*2+(slow?1:0));else m.setDataSource(f.getAbsolutePath());
        m.prepareAsync();
    }
    static String normalize(String v){return v.toLowerCase(Locale.ROOT).replace('‿',' ').replace("’","").replace("'","").trim();}
    void openCourse()throws Exception{
        reset("practice");state=core.state(null);query="";group=0;
        search=new EditText(activity);search.setSingleLine(true);search.setHint(favorites?"在收藏中搜索":"搜英文、中文或编号");
        search.setTextSize(16);search.setInputType(InputType.TYPE_CLASS_TEXT);body.addView(search);
        Button picker=button(row(body),"全部 40 组  ·  选择分组",true,()->{});
        picker.setOnClickListener(v->call(()->{
            String[] labels=new String[groups.length()+1];labels[0]="全部 40 组";
            for(int j=1;j<labels.length;j++)labels[j]=j+"   "+groups.getJSONArray(j-1).getString(0);
            new AlertDialog.Builder(activity).setTitle("练习分组").setItems(labels,(dialog,j)->call(()->{
                group=j;picker.setText(labels[j]+"  ·  选择分组");here=j==0?0:(j-1)*25;search.setText("");refresh(false);
            })).show();
        }));
        index=label(body,"",13,GREEN,true);
        LinearLayout box=column();box.setPadding(dp(9),dp(10),dp(9),dp(10));box.setBackground(bg(NAVY));body.addView(box);
        en=label(box,"",25,Color.WHITE,true);en.setGravity(Gravity.CENTER);en.setTypeface(Typeface.SERIF,Typeface.BOLD);
        cn=label(box,"",17,MINT,false);cn.setGravity(Gravity.CENTER);
        hint=label(box,"",14,MINT,false);hint.setGravity(Gravity.CENTER);
        LinearLayout voices=row(box);
        button(voices,"快女声",true,()->play(null,false));
        button(voices,"慢男声",true,()->play(null,true));
        LinearLayout steps=row(body);
        prev=button(steps,"上一句",true,()->step(-1));
        next=button(steps,"下一句",true,()->step(1));
        LinearLayout flags=row(body);
        star=button(flags,"收藏",true,()->{set("fav:b"+(here+1),!flag("fav",here));refresh(true);});
        learned=button(flags,"掌握",true,()->{set("done:b"+(here+1),!flag("done",here));refresh(true);});
        info=label(body,"",14,MUTED,false);
        label(body,"系统网页组件缺失或兼容性受限，已打开基础模式。可尝试更新或启用系统 WebView，再重新打开听读。",13,MUTED,false);
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int ct,int after){}
            public void onTextChanged(CharSequence s,int st,int before,int ct){}
            public void afterTextChanged(android.text.Editable v){query=normalize(v.toString());call(()->refresh(false));}
        });
        refresh(true);
    }
    void refresh(boolean keep)throws Exception{
        stop();matches.clear();
        boolean number=query.matches("\\d{1,4}");int wanted=number?Integer.parseInt(query):-1;
        for(int n=0;n<rows.length();n++){
            if(favorites&&!flag("fav",n)||group>0&&n/25!=group-1)continue;
            if(query.isEmpty()||(number?n+1==wanted:terms[n].contains(query)))matches.add(n);
        }
        if(!keep||!matches.contains(here))here=matches.isEmpty()?0:matches.get(0);
        paint();
    }
    void step(int by)throws Exception{
        int j=matches.indexOf(here)+by;
        if(j>=0&&j<matches.size()){here=matches.get(j);paint();play(null,false);}
    }
    void paint()throws Exception{
        int i=matches.indexOf(here);
        prev.setEnabled(i>0);next.setEnabled(i>=0&&i+1<matches.size());star.setEnabled(i>=0);learned.setEnabled(i>=0);
        if(i<0){index.setText("共 0 句");en.setText("暂无匹配");cn.setText(favorites?"在练习中点星标收藏。":"请更换关键词或分组。");hint.setText("");info.setText("");return;}
        JSONArray v=rows.getJSONArray(here);
        String k=v.getString(1);
        index.setText(String.format(Locale.ROOT,"%03d   ·   ",here+1)+groups.getJSONArray(here/25).getString(0));
        en.setText(v.getString(0).replace(k.replace('‿',' '),k));cn.setText(v.getString(2));hint.setText(v.getString(3));
        star.setText(flag("fav",here)?"★ 已收藏":"☆ 收藏");learned.setText(flag("done",here)?"已掌握":"标为掌握");
        info.setText((favorites?"收藏":"练习")+"   "+(i+1)+" / "+matches.size()+" 句");
    }
    void editor()throws Exception{
        reset("editor");
        label(body,"粘贴英文朗读",21,NAVY,true);
        EditText input=new EditText(activity);input.setHint("在这里输入英文");input.setMinLines(4);input.setTextSize(16);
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
        label(body,"原文和生成文件保存在“作品”，生成期间请保持应用在前台。",14,MUTED,false);
    }
    void works()throws Exception{
        reset("works");
        label(body,"我的作品",21,NAVY,true);
        java.util.List<JSONObject> list=core.items();
        if(list.isEmpty())label(body,"在“朗读”里粘贴英文，生成第一篇作品。",15,MUTED,false);
        state=core.state(null);
        for(JSONObject m:list){
            String id=m.getString("id");
            JSONArray archived=state.optJSONArray("hide:"+id);
            if(archived!=null&&archived.optBoolean(1))continue;
            label(body,m.getString("title"),17,NAVY,true);
            TextView line=label(body,m.optString("message"),14,MUTED,false);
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
    void updates()throws Exception{
        JSONObject spec=core.updates.action("status");
        if("idle".equals(spec.optString("status"))||"current".equals(spec.optString("status"))||"failed".equals(spec.optString("status")))core.updates.action("check");
        watchUpdate();
    }
    void watchUpdate()throws Exception{
        if(closed)return;
        JSONObject d=core.updates.action("status");String status=d.optString("status");
        if(core.updates.busy()||"preparing".equals(status)){main.postDelayed(()->call(this::watchUpdate),750);return;}
        AlertDialog.Builder b=new AlertDialog.Builder(activity).setTitle("软件更新 · "+d.optString("current"));
        if(status.equals("available"))b.setMessage("找到新版 "+d.optString("latest")).setPositiveButton("下载",(x,i)->call(()->{core.updates.action("download");activity.tip("正在下载更新…");watchUpdate();}));
        else if(status.equals("ready")||status.equals("permission"))b.setMessage("已完成下载与校验。").setPositiveButton("安装",(x,i)->call(()->core.updates.action("install")));
        else b.setMessage(status.equals("current")?"已是最新正式版":d.optString("message","请稍后再试。"));
        b.setNegativeButton("关闭",null).show();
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
