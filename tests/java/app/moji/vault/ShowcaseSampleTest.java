package app.moji.vault;

public final class ShowcaseSampleTest {
    public static void main(String[] args){
        if(ShowcaseSample.ITEMS.size()!=21||ShowcaseSample.activeCount()!=20)throw new AssertionError("sample count");
        if(ShowcaseSample.total()!=265698||ShowcaseSample.paid()!=71935||ShowcaseSample.pending()!=193763)
            throw new AssertionError("sample totals");
        long x=ShowcaseSample.ITEMS.stream().filter(i->i.day==4&&i.active&&i.cents==254).count();
        long claude=ShowcaseSample.ITEMS.stream().filter(i->i.day==10&&i.active&&i.cents==83431).count();
        if(x!=1||claude!=1)throw new AssertionError("reference entries");
        if(!"¥2,656.98".equals(ShowcaseSample.amount(ShowcaseSample.total())))throw new AssertionError("currency formatting");
        System.out.println("Showcase sample totals and entries: PASS");
    }
}
