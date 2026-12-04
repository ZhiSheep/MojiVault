package app.moji.vault;

public final class NotificationEventTrackerTest {
    private static void expect(Object actual,Object expected,String message){
        if(actual!=expected)throw new AssertionError(message+": "+actual+" != "+expected);
    }
    public static void main(String[] args){
        NotificationEventTracker events=new NotificationEventTracker();
        events.baseline("already-visible",100);
        expect(events.posted("already-visible",100),NotificationEventTracker.Event.BASELINE,"existing notification is not imported");
        expect(events.posted("already-visible",200),NotificationEventTracker.Event.NEW,"update after connection is observed");
        expect(events.posted("already-visible",200),NotificationEventTracker.Event.DUPLICATE,"duplicate callback is not counted twice");
        expect(events.posted("already-visible",300),NotificationEventTracker.Event.NEW,"another update is observed");
        events.removed("already-visible");
        expect(events.posted("already-visible",300),NotificationEventTracker.Event.NEW,"a newly posted key is counted after removal");
        events.clear();events.baseline("already-visible",300);
        expect(events.posted("already-visible",300),NotificationEventTracker.Event.BASELINE,"reconnection does not duplicate existing notifications");
        expect(events.posted("other",100),NotificationEventTracker.Event.NEW,"separate source is independent");
        System.out.println("Notification event tracking checks passed");
    }
}
