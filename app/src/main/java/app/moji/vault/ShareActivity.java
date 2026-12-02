package app.moji.vault;

import android.app.Activity;
import android.content.ClipData;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/** A share-sheet entry; the received content is never saved without review. */
public final class ShareActivity extends Activity {
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        try{
            Intent incoming=getIntent();
            if(incoming==null||!Intent.ACTION_SEND.equals(incoming.getAction())||!"text/plain".equals(incoming.getType())){finish();return;}
            CharSequence text=incoming.getCharSequenceExtra(Intent.EXTRA_TEXT);
            ClipData clip=incoming.getClipData();
            if(text==null&&clip!=null&&clip.getItemCount()>0)text=clip.getItemAt(0).getText();
            if(text!=null&&text.length()>SharedText.MAX_BODY)throw new IllegalArgumentException("分享内容超过 5 万字，请缩短后重试");
            SharedText.Draft draft=SharedText.parse(incoming.getStringExtra(Intent.EXTRA_SUBJECT),text==null?null:text.toString());
            Intent editor=new Intent(this,KnowledgeActivity.class)
                    .putExtra(KnowledgeActivity.EXTRA_SHARED_KIND,draft.web?"web":"note")
                    .putExtra(KnowledgeActivity.EXTRA_SHARED_TITLE,draft.title)
                    .putExtra(KnowledgeActivity.EXTRA_SHARED_URL,draft.url)
                    .putExtra(KnowledgeActivity.EXTRA_SHARED_BODY,draft.body);
            startActivity(editor);
        }catch(RuntimeException failure){
            String message=failure instanceof IllegalArgumentException?failure.getMessage():"无法读取分享内容";
            Toast.makeText(this,message==null?"无法读取分享内容":message,Toast.LENGTH_SHORT).show();
        }
        finish();
    }
}
