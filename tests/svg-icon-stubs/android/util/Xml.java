package android.util;

import org.kxml2.io.KXmlParser;
import org.xmlpull.v1.XmlPullParser;

public final class Xml {
    public static XmlPullParser newPullParser(){return new KXmlParser();}
}
