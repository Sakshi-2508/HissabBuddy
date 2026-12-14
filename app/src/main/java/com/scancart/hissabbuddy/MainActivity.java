package com.scancart.hissabbuddy;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.ActivityNotFoundException;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.common.BitMatrix;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int PAPER=0xFFF0EFEB, INK=0xFF252525, MUTED=0xFF67645F, WHITE=0xFFFFFFFF, PINK=0xFFEED2CC, LAVENDER=0xFFDCD2F6, OLIVE=0xFFB9C88C;
    private static final int PAY_REQUEST=601;
    private static final String[] THEMES={"Sunny","Lavender","Sage","Rose"};
    private static final int[] ACCENTS={0xFFFFBE32,0xFFC4B3ED,0xFFB9C88C,0xFFEFB9B0};
    private static final String[] METHODS={"Cash","UPI (outside app)","Card","Other"};
    private Ledger db; private SharedPreferences prefs; private LinearLayout page,nav; private ScrollView scroll;
    private int tab=0, accent=ACCENTS[0]; private String filter="All", pendingId;
    private boolean paymentLaunching=false;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs=getSharedPreferences("hisab_settings",MODE_PRIVATE); db=new Ledger(this);
        if(state!=null){tab=state.getInt("tab",0); filter=state.getString("filter","All"); pendingId=state.getString("pendingId");}
        setContentView(R.layout.activity_main); page=findViewById(R.id.page);nav=findViewById(R.id.navigation);scroll=findViewById(R.id.page_scroll);
        render();
    }
    @Override protected void onSaveInstanceState(Bundle out){out.putInt("tab",tab);out.putString("filter",filter);out.putString("pendingId",pendingId);super.onSaveInstanceState(out);}
    @Override protected void onDestroy(){if(db!=null)db.close();super.onDestroy();}
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private String owner(){return prefs.getString("owner","");} private String buddy(){return prefs.getString("buddy","Buddy");} private String vpa(){return prefs.getString("vpa","");}
    private GradientDrawable bg(int color,int radius){GradientDrawable g=new GradientDrawable();g.setColor(color);g.setCornerRadius(dp(radius));return g;}
    private TextView text(String value,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));t.setIncludeFontPadding(true);return t;}
    private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    private void add(LinearLayout parent,View child){parent.addView(child,new LinearLayout.LayoutParams(-1,-2));}
    private void space(LinearLayout parent,int h){View v=new View(this);parent.addView(v,new LinearLayout.LayoutParams(1,dp(h)));}
    private void line(LinearLayout parent){View v=new View(this);v.setBackgroundColor(0x22000000);parent.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));}
    private void label(LinearLayout parent,String value){add(parent,text(value,13,MUTED,false));}
    private void heading(LinearLayout parent,String value){add(parent,text(value,24,INK,true));}
    private LinearLayout card(LinearLayout parent,int color){LinearLayout c=column();c.setPadding(dp(18),dp(16),dp(18),dp(16));c.setBackground(bg(color,24));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=dp(12);parent.addView(c,p);return c;}
    private TextView button(String title,int color,int fg,Runnable run){TextView b=text(title,15,fg,true);b.setGravity(Gravity.CENTER);b.setPadding(dp(12),dp(13),dp(12),dp(13));b.setMinHeight(dp(48));b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000),bg(color,17),null));b.setClickable(true);b.setFocusable(true);b.setOnClickListener(v->safe(run));return b;}
    private void btn(LinearLayout parent,String title,int color,int fg,Runnable r){add(parent,button(title,color,fg,r));space(parent,8);}
    private void pair(LinearLayout parent,View a,View b){LinearLayout r=row();LinearLayout.LayoutParams pa=new LinearLayout.LayoutParams(0,-2,1);pa.rightMargin=dp(6);r.addView(a,pa);LinearLayout.LayoutParams pb=new LinearLayout.LayoutParams(0,-2,1);pb.leftMargin=dp(6);r.addView(b,pb);add(parent,r);}
    private void safe(Runnable r){try{r.run();}catch(Exception e){error(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage());}}
    private void error(String message){if(!isFinishing())new AlertDialog.Builder(this).setTitle("Oops, Buddy!").setMessage(message).setPositiveButton("OK",null).show();}
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    private String date(long d){return new SimpleDateFormat("dd MMM yyyy • HH:mm",Locale.getDefault()).format(new Date(d));}
    private String money(long n){return Money.display(n);}
    private void go(int index){tab=index;render();}
    private void render(){
        int theme=prefs.getInt("theme",0);accent=ACCENTS[Math.max(0,Math.min(ACCENTS.length-1,theme))];
        page.removeAllViews();nav.removeAllViews();scroll.scrollTo(0,0);
        String[] names={"⌂\nHome","▤\nDiary","◷\nHistory","⚙\nSettings"};
        for(int i=0;i<names.length;i++){final int k=i;TextView b=button(names[i],tab==i?accent:WHITE,tab==i?INK:MUTED,()->go(k));b.setTextSize(12);b.setContentDescription(names[i].substring(2));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(2),0,dp(2),0);nav.addView(b,p);}
        try {switch(tab){case 1:diary();break;case 2:history();break;case 3:settings();break;default:home();}}
        catch(Exception e){page.removeAllViews();heading(page,"Storage error");label(page,e.toString());btn(page,"Try again",accent,INK,this::render);}
    }
    private void home(){
        label(page,"hisab buddy.  /  personal ledger");heading(page,owner().isEmpty()?"Hello, Kharchile! 👋":"Hello, "+owner()+"! 👋");label(page,"Dosti apni jagah, hisab apni jagah.");space(page,18);
        LinearLayout days=row();java.util.Calendar cal=java.util.Calendar.getInstance();for(int i=0;i<7;i++){java.util.Calendar d=(java.util.Calendar)cal.clone();d.add(java.util.Calendar.DAY_OF_YEAR,i-3);TextView t=text(new SimpleDateFormat("EEE\nd",Locale.ENGLISH).format(d.getTime()),12,i==3?INK:MUTED,i==3);t.setGravity(Gravity.CENTER);t.setPadding(0,dp(8),0,dp(8));t.setBackground(bg(i==3?accent:WHITE,14));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(2),0,dp(2),0);days.addView(t,p);}add(page,days);space(page,18);
        long total=db.total();LinearLayout c=card(page,accent);label(c,"Total Kharcha • unsettled");add(c,text(money(total),36,INK,true));space(c,10);line(c);space(c,10);
        LinearLayout mine=column(),theirs=column();label(mine,"Mera Aadha");add(mine,text(money(Money.mine(total)),22,INK,true));label(theirs,"Tera Aadha");add(theirs,text(money(Money.buddy(total)),22,INK,true));pair(c,mine,theirs);space(c,14);
        Ledger.Settlement active=db.active();
        btn(c,active==null?"Hisaab Barabar  →":"View pending request  →",INK,WHITE,()->{if(active!=null)showSettlement(active);else startSettlement();});
        if(active!=null)label(c,"Request pending: "+money(active.share)+" • separate from new kharcha");
        LinearLayout a=action("▦  Scan & Pay","Chalo, pay karo!",PINK,this::paymentOptions),b=action("＋  Add Expense","Aur ek kharcha!",LAVENDER,()->expenseForm(null,null));pair(page,a,b);space(page,22);
        List<Ledger.Expense> pending=db.expenses("status=?","pending");if(!pending.isEmpty()){LinearLayout p=card(page,OLIVE);add(p,text(pending.size()+" payment(s) need checking",16,INK,true));label(p,"Pending payments are not counted yet.");btn(p,"Review payment(s)",WHITE,INK,()->{filter="Pending";go(1);});}
        LinearLayout hr=row();TextView h=text("Kharcha Diary",22,INK,true);hr.addView(h,new LinearLayout.LayoutParams(0,-2,1));hr.addView(button("See all",PAPER,INK,()->{filter="All";go(1);}),new LinearLayout.LayoutParams(-2,-2));add(page,hr);space(page,8);
        List<Ledger.Expense> list=db.expenses(Ledger.FREE);if(list.isEmpty()){LinearLayout empty=card(page,WHITE);add(empty,text("Abhi tak koi kharcha nahi!",17,INK,true));label(empty,"Chamatkar ho gaya. 😂");}else for(int i=0;i<Math.min(5,list.size());i++)expenseTile(page,list.get(i));
    }
    private LinearLayout action(String title,String subtitle,int color,Runnable r){LinearLayout c=column();c.setPadding(dp(15),dp(17),dp(15),dp(17));c.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000),bg(color,23),null));add(c,text(title,16,INK,true));space(c,8);label(c,subtitle);c.setClickable(true);c.setFocusable(true);c.setOnClickListener(v->safe(r));return c;}
    private void diary(){heading(page,"Kharcha Diary");label(page,"Your expenses, your evidence.");space(page,12);btn(page,"＋  Add Expense",accent,INK,()->expenseForm(null,null));
        String[] choices={"All","Unsettled","Pending","Settled","Cancelled"};Spinner sp=spinner(choices,filter);add(page,sp);sp.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(AdapterView<?> p){}public void onItemSelected(AdapterView<?> p,View v,int position,long id){if(!choices[position].equals(filter)){filter=choices[position];render();}}});space(page,12);
        String where=null;switch(filter){case "Unsettled":where=Ledger.FREE;break;case "Pending":where="status='pending'";break;case "Settled":where="settlement_id IN (SELECT id FROM settlements WHERE status='settled')";break;case "Cancelled":where="status='cancelled'";break;}
        List<Ledger.Expense> items=db.expenses(where);if(items.isEmpty())label(card(page,WHITE),"Nothing here yet, Buddy!");else for(Ledger.Expense e:items)expenseTile(page,e);
    }
    private void expenseTile(LinearLayout parent,Ledger.Expense e){LinearLayout c=card(parent,WHITE);LinearLayout r=row();LinearLayout info=column();add(info,text(e.note,17,INK,true));label(info,e.category+" · "+e.method);r.addView(info,new LinearLayout.LayoutParams(0,-2,1));TextView amount=text(money(e.paise),17,INK,true);r.addView(amount,new LinearLayout.LayoutParams(-2,-2));add(c,r);space(c,5);label(c,date(e.date)+" · "+(e.settlementId!=null?"In settlement":e.status));c.setOnClickListener(v->safe(()->expenseDetail(e)));c.setFocusable(true);}
    private void history(){heading(page,"Settlement History");label(page,"Dosti saved, one hisab at a time.");space(page,15);List<Ledger.Settlement> list=db.settlements();if(list.isEmpty())label(card(page,WHITE),"No settlements yet.");for(Ledger.Settlement s:list){LinearLayout c=card(page,WHITE);add(c,text(money(s.share)+"  ·  "+s.buddy,20,INK,true));label(c,date(s.date)+" · "+s.status.toUpperCase(Locale.ROOT));label(c,"Total "+money(s.total));space(c,8);btn(c,"View details",PAPER,INK,()->showSettlement(s));}}
    private void settings(){heading(page,"Settings");label(page,"Make it yours, Buddy.");space(page,16);LinearLayout c=card(page,WHITE);EditText name=field(c,"Your name",owner(),InputType.TYPE_CLASS_TEXT,80),friend=field(c,"Buddy's name",buddy(),InputType.TYPE_CLASS_TEXT,80),id=field(c,"Your receiving UPI ID",vpa(),InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,193);label(c,"Theme");Spinner th=spinner(THEMES,THEMES[Math.max(0,Math.min(3,prefs.getInt("theme",0)))]);add(c,th);space(c,10);btn(c,"Save settings",accent,INK,()->{String value=str(id);if(!value.isEmpty()&&!Upi.validVpa(value))throw new IllegalArgumentException("Invalid receiving UPI ID.");if(!prefs.edit().putString("owner",str(name)).putString("buddy",str(friend).isEmpty()?"Buddy":str(friend)).putString("vpa",value).putInt("theme",th.getSelectedItemPosition()).commit())throw new IllegalStateException("Could not save settings.");toast("Settings saved!");render();});
        LinearLayout privacy=card(page,LAVENDER);add(privacy,text("Private by design",18,INK,true));label(privacy,"Offline SQLite • No login • No bank PIN • No cloud. Uninstalling or clearing app data deletes your records. UPI payments require confirmation in your bank/payment app.");}
    private Spinner spinner(String[] values,String selected){Spinner s=new Spinner(this);ArrayAdapter<String> a=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,values);a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);s.setAdapter(a);for(int i=0;i<values.length;i++)if(values[i].equals(selected)){s.setSelection(i);break;}s.setMinimumHeight(dp(44));return s;}
    private EditText field(LinearLayout c,String title,String initial,int type,int max){label(c,title);EditText e=new EditText(this);e.setSingleLine(true);e.setInputType(type);e.setFilters(new InputFilter[]{new InputFilter.LengthFilter(max)});e.setText(initial);e.setTextColor(INK);e.setTextSize(16);e.setPadding(dp(12),dp(9),dp(12),dp(9));e.setBackground(bg(PAPER,12));e.setMinHeight(dp(48));add(c,e);space(c,12);return e;}
    private String str(EditText e){return e.getText().toString().trim();}
    private LinearLayout dialogBody(){LinearLayout c=column();c.setPadding(dp(20),dp(10),dp(20),dp(12));return c;}
    private ScrollView wrap(LinearLayout c){ScrollView s=new ScrollView(this);s.setFillViewport(false);s.addView(c);return s;}
    private void submit(AlertDialog d,Runnable r){d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{try{r.run();d.dismiss();}catch(Exception e){error(e.getMessage()==null?"Could not save":e.getMessage());}});}
    private void expenseForm(Ledger.Expense old,Upi.Target target){
        boolean pay=target!=null;LinearLayout c=dialogBody();if(pay){add(c,text("Pay to "+target.name(),18,INK,true));label(c,target.vpa());space(c,10);label(c,"Verify recipient and amount before opening your UPI app.");space(c,8);}
        String preNote=old!=null?old.note:pay?(target.note().isEmpty()?target.name():target.note()):"";
        EditText note=field(c,"Expense note",preNote,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES,160);
        Long fixed=pay?target.fixedPaise():null;EditText amount=field(c,"Amount (₹)",old!=null?Money.decimal(old.paise):fixed!=null?Money.decimal(fixed):"",InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL,11);if(fixed!=null){amount.setEnabled(false);label(c,"Amount fixed by merchant QR.");}
        label(c,"Category");Spinner category=spinner(Money.CATEGORIES,old!=null?old.category:"Auto");add(c,category);space(c,8);Spinner method=spinner(METHODS,old!=null?old.method:"Cash");boolean methodEditable=!pay&&(old==null||old.recipient.isEmpty());if(methodEditable){label(c,"Payment method");add(c,method);}else if(old!=null)label(c,"Recorded via UPI intent");
        if(pay){label(c,"The payment is saved as pending until you confirm the bank debit.");}
        AlertDialog d=new AlertDialog.Builder(this).setTitle(pay?"Chalo, Pay Karo":old!=null?"Edit Kharcha":"Aur Ek Kharcha!").setView(wrap(c)).setNegativeButton("Cancel",null).setPositiveButton(pay?"Choose UPI app":"Save Kharcha",null).create();d.show();submit(d,()->{String n=str(note);if(n.isEmpty())throw new IllegalArgumentException("Add an expense note.");long p=Money.parse(str(amount));String cat=category.getSelectedItem().toString();if(cat.equals("Auto"))cat=Money.category(n+(pay?" "+target.name():""));if(pay){String link=target.payment(p,n);launchPayment(link,n,p,cat,target.vpa());}else if(old!=null){db.edit(old.id,n,p,cat,methodEditable?method.getSelectedItem().toString():old.method);toast("Kharcha updated");render();}else{db.add(n,p,cat,method.getSelectedItem().toString(),"confirmed","");toast("Aur ek kharcha! 💸");render();}});
    }
    private void paymentOptions(){new AlertDialog.Builder(this).setTitle("Scan & Pay").setItems(new String[]{"Scan UPI QR","Enter UPI ID","Paste UPI link"},(d,w)->safe(()->{if(w==0){IntentIntegrator i=new IntentIntegrator(this);i.setDesiredBarcodeFormats(IntentIntegrator.QR_CODE);i.setPrompt("Scan a merchant UPI QR");i.setBeepEnabled(false);i.setOrientationLocked(true);i.initiateScan();}else if(w==1)manualRecipient();else pasteRecipient();})).show();}
    private void manualRecipient(){LinearLayout c=dialogBody();EditText id=field(c,"Recipient UPI ID","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,193);EditText n=field(c,"Recipient name (optional)","",InputType.TYPE_CLASS_TEXT,80);AlertDialog d=new AlertDialog.Builder(this).setTitle("Pay using UPI ID").setView(wrap(c)).setNegativeButton("Cancel",null).setPositiveButton("Continue",null).create();d.show();submit(d,()->expenseForm(null,Upi.manual(str(id),str(n))));}
    private void pasteRecipient(){LinearLayout c=dialogBody();EditText link=field(c,"UPI payment link","",InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI,4096);AlertDialog d=new AlertDialog.Builder(this).setTitle("Paste UPI link").setView(wrap(c)).setNegativeButton("Cancel",null).setPositiveButton("Continue",null).create();d.show();submit(d,()->expenseForm(null,Upi.parse(str(link))));}
    private void launchPayment(String link,String note,long p,String category,String recipient){
        if(paymentLaunching)throw new IllegalStateException("A payment is already open.");Intent intent=new Intent(Intent.ACTION_VIEW,Uri.parse(link));
        if(getPackageManager().queryIntentActivities(intent,0).isEmpty())throw new IllegalStateException("No compatible UPI app installed. Pay separately and add a manual expense.");
        pendingId=db.add(note,p,category,"UPI","pending",recipient);paymentLaunching=true;render();
        try{startActivityForResult(Intent.createChooser(intent,"Pay with UPI"),PAY_REQUEST);}catch(ActivityNotFoundException|SecurityException e){paymentLaunching=false;db.response(pendingId,"Could not launch payment app");pendingId=null;error("Could not open UPI app. Check the pending record; do not retry blindly.");}
    }
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
        IntentResult scan=IntentIntegrator.parseActivityResult(request,result,data);if(scan!=null){if(scan.getContents()!=null)safe(()->expenseForm(null,Upi.parse(scan.getContents())));return;}
        if(request==PAY_REQUEST){paymentLaunching=false;String id=pendingId;pendingId=null;safe(()->{if(id==null){render();return;}String response=data==null?"":data.getStringExtra("response");if(response==null&&data!=null)response=data.getDataString();if(response==null)response="";db.response(id,"Result code "+result+"; "+response.substring(0,Math.min(1000,response.length())));render();Ledger.Expense e=db.expense(id);if(e!=null&&e.status.equals("pending"))resolvePayment(e);});}
    }
    private void expenseDetail(Ledger.Expense e){LinearLayout c=dialogBody();add(c,text(money(e.paise),30,INK,true));label(c,e.category+" · "+e.method);label(c,date(e.date));label(c,"Status: "+e.status+(e.settlementId!=null?" · Locked in settlement":""));if(!e.recipient.isEmpty())label(c,"Recipient: "+e.recipient);if(!e.reference.isEmpty())label(c,"Reference: "+e.reference);space(c,12);
        AlertDialog d=new AlertDialog.Builder(this).setTitle(e.note).setView(wrap(c)).setPositiveButton("Close",null).create();
        if(e.status.equals("pending"))btn(c,"Check and confirm payment",accent,INK,()->{d.dismiss();resolvePayment(e);});
        if(e.settlementId==null&&e.status.equals("confirmed"))btn(c,"Edit expense",LAVENDER,INK,()->{d.dismiss();expenseForm(e,null);});
        if(e.settlementId==null)btn(c,"Delete record",PINK,INK,()->new AlertDialog.Builder(this).setTitle("Delete expense?").setMessage("This only deletes the local record. It does not refund or cancel a UPI payment.").setNegativeButton("Keep",null).setPositiveButton("Delete",(x,y)->safe(()->{db.delete(e.id);d.dismiss();render();})).show());d.show();}
    private void resolvePayment(Ledger.Expense e){LinearLayout c=dialogBody();add(c,text(e.note+" · "+money(e.paise),20,INK,true));label(c,"Check your bank or UPI app. Confirm only after an actual debit. A returned success message is not proof of payment.");space(c,10);EditText amount=field(c,"Actual amount debited (₹)",Money.decimal(e.paise),InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL,11);EditText ref=field(c,"Bank reference (optional)","",InputType.TYPE_CLASS_TEXT,120);if(!e.response.isEmpty())label(c,"Unverified payment response: "+e.response);AlertDialog d=new AlertDialog.Builder(this).setTitle("Payment check").setView(wrap(c)).setPositiveButton("Confirm paid",null).setNegativeButton("Later",null).setNeutralButton("Not paid",null).create();d.show();submit(d,()->{db.resolve(e.id,true,str(ref),Money.parse(str(amount)));render();toast("Payment recorded!");});d.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->new AlertDialog.Builder(this).setTitle("Mark not paid?").setMessage("Only mark not paid if you checked that no debit occurred.").setNegativeButton("Keep pending",null).setPositiveButton("Not paid",(a,b)->safe(()->{db.resolve(e.id,false,"",e.paise);d.dismiss();render();})).show());}
    private void startSettlement(){long total=db.total();if(Money.buddy(total)<=0){toast("Abhi settle karne ko kuch nahi!");return;}if(owner().trim().isEmpty()||!Upi.validVpa(vpa())){new AlertDialog.Builder(this).setTitle("Set receiving UPI ID").setMessage("Save your name and your own UPI ID in Settings first.").setPositiveButton("Settings",(d,w)->go(3)).setNegativeButton("Cancel",null).show();return;}new AlertDialog.Builder(this).setTitle("Hisaab Barabar?").setMessage("Total kharcha: "+money(total)+"\n"+buddy()+" owes you "+money(Money.buddy(total))+".\n\nThis locks current confirmed expenses into a request. New expenses will remain separate.").setNegativeButton("Cancel",null).setPositiveButton("Create request",(d,w)->safe(()->{Ledger.Settlement s=db.create(owner(),buddy(),vpa());render();showSettlement(s);})).show();}
    private void showSettlement(Ledger.Settlement s){LinearLayout c=dialogBody();label(c,s.status.toUpperCase(Locale.ROOT)+" · "+date(s.date));add(c,text(money(s.share),36,INK,true));label(c,s.buddy+" ka aadha · Total "+money(s.total));label(c,"Pay to "+s.owner+" ("+s.vpa+")");space(c,10);List<Ledger.Expense> included=db.expenses("settlement_id=?",s.id);for(Ledger.Expense e:included)label(c,e.note+" — "+money(e.paise));if(s.status.equals("cancelled"))label(c,"Cancelled requests release expenses back into the diary.");
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Hisaab Barabar").setView(wrap(c)).setPositiveButton("Close",null).create();
        if(s.status.equals("pending")){space(c,12);try{ImageView qr=new ImageView(this);qr.setImageBitmap(qr(s.link()));qr.setContentDescription("UPI payment QR for "+money(s.share));qr.setScaleType(ImageView.ScaleType.FIT_CENTER);add(c,qr);qr.getLayoutParams().height=dp(230);}catch(Exception ex){label(c,"QR unavailable. Use copy/share payment link.");}
            label(c,"Verify recipient and amount. QR can be scanned from another phone.");space(c,8);btn(c,"Share payment request",accent,INK,()->share(s));btn(c,"Copy UPI link",LAVENDER,INK,()->{ClipboardManager clip=(ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);clip.setPrimaryClip(ClipData.newPlainText("UPI link",s.link()));toast("Copied!");});
            btn(c,"Confirm money received",OLIVE,INK,()->new AlertDialog.Builder(this).setTitle("Money actually received?").setMessage("Check your bank account for the full "+money(s.share)+". Only confirm if received.").setNegativeButton("Not yet",null).setPositiveButton("Received",(a,b)->safe(()->{db.finish(s.id,true);d.dismiss();render();toast("Dosti saved! 🤝");})).show());
            btn(c,"Cancel unpaid request",PINK,INK,()->new AlertDialog.Builder(this).setTitle("Cancel request?").setMessage("Cancel only if unpaid. Shared UPI links cannot be revoked; tell your buddy not to use the old link.").setNegativeButton("Keep",null).setPositiveButton("Cancel request",(a,b)->safe(()->{db.finish(s.id,false);d.dismiss();render();})).show());}
        d.show();}
    private Bitmap qr(String link)throws Exception{BitMatrix m=new QRCodeWriter().encode(link,BarcodeFormat.QR_CODE,640,640);int w=m.getWidth(),h=m.getHeight();int[] pixels=new int[w*h];for(int y=0;y<h;y++)for(int x=0;x<w;x++)pixels[y*w+x]=m.get(x,y)?Color.BLACK:Color.WHITE;return Bitmap.createBitmap(pixels,w,h,Bitmap.Config.ARGB_8888);}
    private void share(Ledger.Settlement s){String message="Hey "+s.buddy+"! Aadha de de yaar 😄\nTotal kharcha: "+money(s.total)+"\nYour share: "+money(s.share)+"\nPay to "+s.owner+" ("+s.vpa+")\n"+s.link()+"\nPlease verify recipient and amount before paying.";Intent i=new Intent(Intent.ACTION_SEND);i.setType("text/plain");i.putExtra(Intent.EXTRA_TEXT,message);startActivity(Intent.createChooser(i,"Share payment request"));}
}
