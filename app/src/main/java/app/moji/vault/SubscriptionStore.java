package app.moji.vault;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Local, user-maintained subscriptions. Confirmations are snapshots, not bank transactions. */
final class SubscriptionStore extends SQLiteOpenHelper {
    private static SubscriptionStore instance;
    static synchronized SubscriptionStore get(Context c) {
        if (instance == null) instance = new SubscriptionStore(c.getApplicationContext());
        return instance;
    }
    private final Context context;
    private SubscriptionStore(Context c) { super(c, "subscriptions.db", null, 2); context=c;setWriteAheadLoggingEnabled(true); }
    @Override public void onConfigure(SQLiteDatabase db) { db.setForeignKeyConstraintsEnabled(true); }
    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE wallet (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, currency TEXT NOT NULL, balance INTEGER NOT NULL, cny INTEGER, brand TEXT NOT NULL, dark INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE plan (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL, brand TEXT NOT NULL, amount INTEGER NOT NULL, currency TEXT NOT NULL, cny INTEGER, first_day TEXT NOT NULL, cycle TEXT NOT NULL, wallet_id INTEGER REFERENCES wallet(id) ON DELETE SET NULL, end_day TEXT, note TEXT NOT NULL)");
        db.execSQL("CREATE TABLE payment (plan_id INTEGER NOT NULL REFERENCES plan(id) ON DELETE CASCADE, due_day TEXT NOT NULL, amount INTEGER NOT NULL, currency TEXT NOT NULL, cny INTEGER, PRIMARY KEY(plan_id,due_day))");
        createPauses(db);
        db.execSQL("CREATE INDEX payment_day ON payment(due_day)");
    }
    private static void createPauses(SQLiteDatabase db){db.execSQL("CREATE TABLE plan_pause (plan_id INTEGER NOT NULL REFERENCES plan(id) ON DELETE CASCADE, start_day TEXT NOT NULL, end_day TEXT NOT NULL, PRIMARY KEY(plan_id,start_day))");}
    @Override public void onUpgrade(SQLiteDatabase db,int oldVersion,int newVersion) {
        if(oldVersion==1&&newVersion==2){createPauses(db);return;}throw new IllegalStateException("无法打开此版本的订阅数据");
    }
    static final class Snapshot {
        final List<SubscriptionMath.Plan> plans;
        final List<SubscriptionMath.Wallet> wallets;
        final List<SubscriptionMath.Payment> payments;
        Snapshot(List<SubscriptionMath.Plan> p,List<SubscriptionMath.Wallet> w,List<SubscriptionMath.Payment> q) { plans=p;wallets=w;payments=q; }
    }
    Snapshot load(YearMonth month,LocalDate today) {
        SQLiteDatabase db=getReadableDatabase();
        List<SubscriptionMath.Plan> plans=new ArrayList<>();List<SubscriptionMath.Wallet> wallets=new ArrayList<>();List<SubscriptionMath.Payment> payments=new ArrayList<>();
        try(Cursor c=db.rawQuery("SELECT id,name,brand,amount,currency,cny,first_day,cycle,wallet_id,end_day,note FROM plan ORDER BY name COLLATE NOCASE,id",null)) {
            while(c.moveToNext())plans.add(plan(c));
        }
        java.util.Map<Long,SubscriptionMath.Plan> byId=new java.util.HashMap<>();for(SubscriptionMath.Plan p:plans)byId.put(p.id,p);
        try(Cursor c=db.rawQuery("SELECT plan_id,start_day,end_day FROM plan_pause ORDER BY start_day",null)){
            while(c.moveToNext()){SubscriptionMath.Plan p=byId.get(c.getLong(0));if(p!=null)p.pauses.add(new SubscriptionMath.Pause(LocalDate.parse(c.getString(1)),LocalDate.parse(c.getString(2))));}
        }
        try(Cursor c=db.rawQuery("SELECT id,name,currency,balance,cny,brand,dark FROM wallet ORDER BY id",null)) {
            while(c.moveToNext())wallets.add(new SubscriptionMath.Wallet(c.getLong(0),c.getString(1),c.getString(2),c.getLong(3),nullableLong(c,4),c.getString(5),c.getInt(6)!=0));
        }
        try(Cursor c=db.rawQuery("SELECT plan_id,due_day,amount,currency,cny FROM payment WHERE (due_day>=? AND due_day<?) OR due_day>=? ORDER BY due_day",
                new String[]{month.atDay(1).withDayOfYear(1).toString(),month.atDay(1).withDayOfYear(1).plusYears(1).toString(),today.toString()})) {
            while(c.moveToNext())payments.add(new SubscriptionMath.Payment(c.getLong(0),LocalDate.parse(c.getString(1)),c.getLong(2),c.getString(3),nullableLong(c,4)));
        }
        return new Snapshot(plans,wallets,payments);
    }
    private static SubscriptionMath.Plan plan(Cursor c) {
        return new SubscriptionMath.Plan(c.getLong(0),c.getString(1),c.getString(2),c.getLong(3),c.getString(4),nullableLong(c,5),LocalDate.parse(c.getString(6)),SubscriptionMath.Cycle.valueOf(c.getString(7)),nullableLong(c,8),c.isNull(9)?null:LocalDate.parse(c.getString(9)),c.getString(10));
    }
    private static Long nullableLong(Cursor c,int i){return c.isNull(i)?null:c.getLong(i);}
    private static void optional(ContentValues v,String key,Long value){if(value==null)v.putNull(key);else v.put(key,value);}
    private static String cleanName(String value) {
        String s=value==null?"":value.trim();if(s.isEmpty()||s.length()>100)throw new IllegalArgumentException("请填写不超过 100 字的名称");return s;
    }
    private static void currency(String value){if(!java.util.Arrays.asList("CNY","USD","EUR","GBP","HKD","TRY","JPY").contains(value))throw new IllegalArgumentException("不支持的币种");}
    long savePlan(SubscriptionMath.Plan p) {
        String name=cleanName(p.name);currency(p.currency);
        if(p.amountMinor<=0||p.first==null||p.first.getYear()<1900||p.first.getYear()>2100||p.cycle==null)throw new IllegalArgumentException("请填写有效的金额和日期");
        if(p.cnyMinor!=null&&p.cnyMinor<0)throw new IllegalArgumentException("折合金额不能为负数");
        String note=p.note==null?"":p.note.trim();if(note.length()>1000)throw new IllegalArgumentException("备注过长");
        ContentValues v=new ContentValues();v.put("name",name);v.put("brand",p.brand);v.put("amount",p.amountMinor);v.put("currency",p.currency);
        optional(v,"cny",p.currency.equals("CNY")?Long.valueOf(p.amountMinor):p.cnyMinor);v.put("first_day",p.first.toString());v.put("cycle",p.cycle.name());
        optional(v,"wallet_id",p.walletId);if(p.end==null)v.putNull("end_day");else v.put("end_day",p.end.toString());v.put("note",note);
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{
            long result;
            if(p.id==0){try(Cursor c=db.rawQuery("SELECT count(*) FROM plan",null)){if(c.moveToFirst()&&c.getInt(0)>=1000)throw new IllegalArgumentException("订阅已达到上限");}result=db.insertOrThrow("plan",null,v);}
            else{
                LocalDate oldEnd;
                try(Cursor c=db.rawQuery("SELECT end_day FROM plan WHERE id=?",new String[]{String.valueOf(p.id)})){
                    if(!c.moveToFirst())throw new IllegalStateException("订阅已不存在");oldEnd=c.isNull(0)?null:LocalDate.parse(c.getString(0));
                }
                if(db.update("plan",v,"id=?",new String[]{String.valueOf(p.id)})!=1)throw new IllegalStateException("订阅已不存在");
                if(oldEnd!=null&&p.end==null){
                    LocalDate start=oldEnd.plusDays(1),end=LocalDate.now().minusDays(1);
                    if(!end.isBefore(start)){ContentValues gap=new ContentValues();gap.put("plan_id",p.id);gap.put("start_day",start.toString());gap.put("end_day",end.toString());db.insertWithOnConflict("plan_pause",null,gap,SQLiteDatabase.CONFLICT_IGNORE);}
                }
                result=p.id;
            }
            db.setTransactionSuccessful();return result;
        }finally{db.endTransaction();VpsLink.kick(context);}
    }
    long saveWallet(SubscriptionMath.Wallet w) {
        String name=cleanName(w.name);currency(w.currency);ContentValues v=new ContentValues();v.put("name",name);v.put("currency",w.currency);v.put("balance",w.balanceMinor);
        optional(v,"cny",w.currency.equals("CNY")?Long.valueOf(w.balanceMinor):w.cnyMinor);v.put("brand",w.brand);v.put("dark",w.dark?1:0);
        SQLiteDatabase db=getWritableDatabase();if(w.id==0){try(Cursor c=db.rawQuery("SELECT count(*) FROM wallet",null)){if(c.moveToFirst()&&c.getInt(0)>=100)throw new IllegalArgumentException("钱包已达到上限");}return db.insertOrThrow("wallet",null,v);}
        if(db.update("wallet",v,"id=?",new String[]{String.valueOf(w.id)})!=1)throw new IllegalStateException("钱包已不存在");return w.id;
    }
    void setPaid(long planId,LocalDate date,boolean paid) {
        SQLiteDatabase db=getWritableDatabase();db.beginTransaction();try{
            if(!paid)db.delete("payment","plan_id=? AND due_day=?",new String[]{String.valueOf(planId),date.toString()});
            else {
                SubscriptionMath.Plan p;
                try(Cursor c=db.rawQuery("SELECT id,name,brand,amount,currency,cny,first_day,cycle,wallet_id,end_day,note FROM plan WHERE id=?",new String[]{String.valueOf(planId)})) {
                    if(!c.moveToFirst())throw new IllegalStateException("订阅已不存在");p=plan(c);
                }
                try(Cursor c=db.rawQuery("SELECT start_day,end_day FROM plan_pause WHERE plan_id=?",new String[]{String.valueOf(planId)})){
                    while(c.moveToNext())p.pauses.add(new SubscriptionMath.Pause(LocalDate.parse(c.getString(0)),LocalDate.parse(c.getString(1))));
                }
                boolean valid=false;for(SubscriptionMath.Entry e:SubscriptionMath.inMonth(Collections.singletonList(p),Collections.emptyList(),YearMonth.from(date)))if(e.date.equals(date)){valid=true;break;}
                if(!valid)throw new IllegalStateException("该日期的订阅已变更，请重新打开");
                ContentValues v=new ContentValues();v.put("plan_id",planId);v.put("due_day",date.toString());v.put("amount",p.amountMinor);v.put("currency",p.currency);optional(v,"cny",p.cnyMinor);
                db.insertWithOnConflict("payment",null,v,SQLiteDatabase.CONFLICT_IGNORE);
            }
            db.setTransactionSuccessful();
        }finally{db.endTransaction();VpsLink.kick(context);}
    }
    void deletePlan(long id){getWritableDatabase().delete("plan","id=?",new String[]{String.valueOf(id)});VpsLink.kick(context);}
    void deleteWallet(long id){getWritableDatabase().delete("wallet","id=?",new String[]{String.valueOf(id)});}
}
