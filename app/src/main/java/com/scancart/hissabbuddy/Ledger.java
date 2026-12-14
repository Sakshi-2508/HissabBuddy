package com.scancart.hissabbuddy;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class Ledger extends SQLiteOpenHelper {
    static final String FREE = "status='confirmed' AND settlement_id IS NULL";
    static final String CREATE_SETTLEMENTS = "CREATE TABLE settlements(id TEXT PRIMARY KEY, date INTEGER NOT NULL, status TEXT NOT NULL CHECK(status IN ('pending','settled','cancelled')), vpa TEXT NOT NULL, owner TEXT NOT NULL, buddy TEXT NOT NULL, total INTEGER NOT NULL CHECK(total>0), share INTEGER NOT NULL CHECK(share>0), finished INTEGER NOT NULL DEFAULT 0)";
    static final String CREATE_EXPENSES = "CREATE TABLE expenses(id TEXT PRIMARY KEY, note TEXT NOT NULL, category TEXT NOT NULL, method TEXT NOT NULL, date INTEGER NOT NULL, status TEXT NOT NULL CHECK(status IN ('confirmed','pending','cancelled')), paise INTEGER NOT NULL CHECK(paise>0), recipient TEXT NOT NULL DEFAULT '', reference TEXT NOT NULL DEFAULT '', response TEXT NOT NULL DEFAULT '', settlement_id TEXT REFERENCES settlements(id))";
    static final String ONE_PENDING = "CREATE UNIQUE INDEX one_pending ON settlements(status) WHERE status='pending'";
    public Ledger(Context c) { super(c.getApplicationContext(), "hisab_buddy_java.db", null, 1); }
    @Override public void onConfigure(SQLiteDatabase d) { d.setForeignKeyConstraintsEnabled(true); }
    @Override public void onCreate(SQLiteDatabase d) { d.execSQL(CREATE_SETTLEMENTS); d.execSQL(CREATE_EXPENSES); d.execSQL(ONE_PENDING); }
    @Override public void onUpgrade(SQLiteDatabase d, int oldVersion, int newVersion) { throw new IllegalStateException("Unsupported database upgrade"); }
    private static String s(Cursor c, String k) { return c.getString(c.getColumnIndexOrThrow(k)); }
    private static long n(Cursor c, String k) { return c.getLong(c.getColumnIndexOrThrow(k)); }
    private static void check(int changed) { if (changed != 1) throw new IllegalStateException("This record has changed or is locked."); }
    public static final class Expense {
        public final String id,note,category,method,status,recipient,reference,response,settlementId;
        public final long date,paise;
        Expense(Cursor c) { id=s(c,"id"); note=s(c,"note"); category=s(c,"category"); method=s(c,"method"); status=s(c,"status"); recipient=s(c,"recipient"); reference=s(c,"reference"); response=s(c,"response"); settlementId=s(c,"settlement_id"); date=n(c,"date"); paise=n(c,"paise"); }
    }
    public static final class Settlement {
        public final String id,status,vpa,owner,buddy;
        public final long date,total,share,finished;
        Settlement(Cursor c) { id=s(c,"id"); status=s(c,"status"); vpa=s(c,"vpa"); owner=s(c,"owner"); buddy=s(c,"buddy"); date=n(c,"date"); total=n(c,"total"); share=n(c,"share"); finished=n(c,"finished"); }
        public String link() { return Upi.manual(vpa,owner).payment(share,"Hisab Buddy settlement"); }
    }
    public List<Expense> expenses(String where, String... args) {
        List<Expense> list=new ArrayList<>();
        try(Cursor c=getReadableDatabase().query("expenses",null,where,args,null,null,"date DESC, id DESC")) { while(c.moveToNext()) list.add(new Expense(c)); }
        return list;
    }
    public Expense expense(String id) { List<Expense> l=expenses("id=?",id); return l.isEmpty()?null:l.get(0); }
    public List<Settlement> settlements() {
        List<Settlement> list=new ArrayList<>();
        try(Cursor c=getReadableDatabase().query("settlements",null,null,null,null,null,"date DESC")) { while(c.moveToNext()) list.add(new Settlement(c)); }
        return list;
    }
    public Settlement active() { for(Settlement s:settlements()) if(s.status.equals("pending")) return s; return null; }
    public long total() { return total(getReadableDatabase()); }
    private long total(SQLiteDatabase d) { try(Cursor c=d.rawQuery("SELECT COALESCE(SUM(paise),0) FROM expenses WHERE "+FREE,null)) { c.moveToFirst(); return c.getLong(0); } }
    public String add(String note,long paise,String category,String method,String status,String recipient) {
        String id=UUID.randomUUID().toString(); ContentValues v=new ContentValues();
        v.put("id",id); v.put("note",note); v.put("paise",paise); v.put("category",category); v.put("method",method); v.put("status",status); v.put("recipient",recipient); v.put("date",System.currentTimeMillis());
        getWritableDatabase().insertOrThrow("expenses",null,v); return id;
    }
    public void edit(String id,String note,long paise,String category,String method) {
        ContentValues v=new ContentValues(); v.put("note",note);v.put("paise",paise);v.put("category",category);v.put("method",method);
        check(getWritableDatabase().update("expenses",v,"id=? AND "+FREE,new String[]{id}));
    }
    public void delete(String id) { check(getWritableDatabase().delete("expenses","id=? AND settlement_id IS NULL",new String[]{id})); }
    public void response(String id,String text) { ContentValues v=new ContentValues();v.put("response",text);getWritableDatabase().update("expenses",v,"id=? AND status='pending'",new String[]{id}); }
    public void resolve(String id,boolean paid,String reference,long actual) {
        ContentValues v=new ContentValues();v.put("status",paid?"confirmed":"cancelled");v.put("reference",reference);if(paid)v.put("paise",actual);
        check(getWritableDatabase().update("expenses",v,"id=? AND status='pending' AND settlement_id IS NULL",new String[]{id}));
    }
    public Settlement create(String owner,String buddy,String vpa) {
        if(owner.trim().isEmpty() || !Upi.validVpa(vpa)) throw new IllegalArgumentException("Save your name and receiving UPI ID in Settings first.");
        SQLiteDatabase d=getWritableDatabase(); String id=UUID.randomUUID().toString(); d.beginTransaction();
        try {
            try(Cursor c=d.rawQuery("SELECT 1 FROM settlements WHERE status='pending'",null)) { if(c.moveToFirst())throw new IllegalStateException("Finish your current request first."); }
            long total=total(d),share=Money.buddy(total);if(share<=0)throw new IllegalStateException("Not enough expenses to settle.");
            ContentValues v=new ContentValues();v.put("id",id);v.put("date",System.currentTimeMillis());v.put("status","pending");v.put("vpa",vpa);v.put("owner",owner);v.put("buddy",buddy);v.put("total",total);v.put("share",share);d.insertOrThrow("settlements",null,v);
            ContentValues lock=new ContentValues();lock.put("settlement_id",id);d.update("expenses",lock,FREE,null);d.setTransactionSuccessful();
        } finally { d.endTransaction(); }
        for(Settlement s:settlements()) if(s.id.equals(id))return s;
        throw new IllegalStateException("Settlement not found.");
    }
    public void finish(String id,boolean received) {
        SQLiteDatabase d=getWritableDatabase();d.beginTransaction();
        try { ContentValues v=new ContentValues();v.put("status",received?"settled":"cancelled");v.put("finished",System.currentTimeMillis());check(d.update("settlements",v,"id=? AND status='pending'",new String[]{id}));
            if(!received){ContentValues unlock=new ContentValues();unlock.putNull("settlement_id");d.update("expenses",unlock,"settlement_id=?",new String[]{id});}d.setTransactionSuccessful();
        } finally {d.endTransaction();}
    }
}

