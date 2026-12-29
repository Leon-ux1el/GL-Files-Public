package com.gl.files;
import static com.gl.files.Ui.tr;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Shared app-owned dialogs; platform account/file pickers remain Android UI. */
public final class GlDialog extends AlertDialog {
 final Builder data;final Map<Integer,Button> buttons=new HashMap<>();
 GlDialog(Builder b){super(b.context);data=b;setCancelable(b.cancelable);}
 int dp(float n){return(int)(getContext().getResources().getDisplayMetrics().density*n+.5f);}
 TextView text(CharSequence value,int size,int color){TextView t=new TextView(getContext());t.setText(value);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
 private int anchorOffset(){
  if(data.anchor==null||!data.anchor.isAttachedToWindow())return 0;
  android.graphics.Rect frame=new android.graphics.Rect();data.anchor.getWindowVisibleDisplayFrame(frame);int[] location=new int[2];data.anchor.getLocationOnScreen(location);
  return Math.max(0,location[1]+data.anchor.getHeight()-frame.top+dp(4));
 }
 private int availableHeight(){
  Context c=data.context;while(c instanceof ContextWrapper&&!(c instanceof Activity)){Context next=((ContextWrapper)c).getBaseContext();if(next==c)break;c=next;}
  android.graphics.Rect visible=new android.graphics.Rect();
  if(c instanceof Activity)((Activity)c).getWindow().getDecorView().getWindowVisibleDisplayFrame(visible);
  int height=visible.height()>0?visible.height():getContext().getResources().getDisplayMetrics().heightPixels;
  return Math.max(dp(160),height-anchorOffset());
 }
 @Override protected void onCreate(Bundle state){
  super.onCreate(state);
  LinearLayout panel=UiKit.panel(getContext());panel.setPadding(dp(12),dp(12),dp(12),dp(12));
  if(data.title!=null){TextView title=text(data.title,17,Ui.colors.text);title.setTypeface(null,android.graphics.Typeface.BOLD);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setPadding(dp(8),dp(3),dp(8),dp(12));panel.addView(title);}
  LinearLayout content=new LinearLayout(getContext());content.setOrientation(LinearLayout.VERTICAL);
  if(data.message!=null){TextView message=text(data.message,14,Ui.colors.muted);message.setTextIsSelectable(true);message.setLineSpacing(dp(2),1);message.setPadding(dp(8),dp(4),dp(8),dp(12));content.addView(message);}
  if(data.custom!=null){UiKit.styleForm(data.custom);ViewGroup parent=(ViewGroup)data.custom.getParent();if(parent!=null)parent.removeView(data.custom);content.addView(data.custom);}
  if(data.items!=null)for(int i=0;i<data.items.length;i++){
   final int which=i;String item=String.valueOf(data.items[i]);LinearLayout row=new LinearLayout(getContext());row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(10),dp(9),dp(10),dp(9));UiKit.rowTouch(row);
   row.addView(new Art.Icon(getContext(),icon(item),Ui.colors.accent),new LinearLayout.LayoutParams(dp(22),dp(22)));
   TextView label=text(item,14,Ui.colors.link);label.setPadding(dp(12),0,0,0);label.setMaxLines(3);label.setEllipsize(android.text.TextUtils.TruncateAt.END);row.addView(label,new LinearLayout.LayoutParams(0,-2,1));
   content.addView(row,new LinearLayout.LayoutParams(-1,-2));row.setOnClickListener(v->{dismiss();if(data.itemClick!=null)data.itemClick.onClick(this,which);});
   if(i<data.items.length-1){LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(-1,dp(.5f));line.leftMargin=dp(44);line.rightMargin=dp(10);content.addView(UiKit.divider(getContext()),line);}
  }
  ScrollView scroll=new ScrollView(getContext()){
   @Override protected void onMeasure(int width,int height){
    int reserved=dp(24+(data.title!=null?64:0)+(data.labels.isEmpty()?0:72));
    int max=Math.max(dp(64),(int)(availableHeight()*.80f)-reserved);
    if(MeasureSpec.getMode(height)!=MeasureSpec.UNSPECIFIED)max=Math.min(max,MeasureSpec.getSize(height));
    super.onMeasure(width,MeasureSpec.makeMeasureSpec(Math.max(1,max),MeasureSpec.AT_MOST));
   }
  };
  scroll.setFillViewport(false);scroll.setClipToPadding(false);scroll.setVerticalScrollBarEnabled(true);scroll.addView(content);panel.addView(scroll,new LinearLayout.LayoutParams(-1,-2));
  if(!data.labels.isEmpty()){
   LinearLayout footer=new LinearLayout(getContext());footer.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);footer.setPadding(0,dp(10),0,0);int count=data.labels.size(),index=0;
   for(int which:new int[]{BUTTON_NEGATIVE,BUTTON_NEUTRAL,BUTTON_POSITIVE})if(data.labels.containsKey(which)){
    Button button=new Button(getContext());button.setAllCaps(false);button.setText(data.labels.get(which));button.setTextColor(which==BUTTON_NEGATIVE?Ui.colors.muted:Ui.colors.link);button.setTextSize(13);button.setMinWidth(0);button.setMinimumWidth(0);button.setMinHeight(0);button.setMinimumHeight(dp(44));button.setMaxLines(3);button.setPadding(dp(8),dp(8),dp(8),dp(8));
    if(which==BUTTON_POSITIVE)UiKit.primary(button);else UiKit.rowTouch(button);button.setMinimumHeight(dp(44));
    LinearLayout.LayoutParams lp=count==1?new LinearLayout.LayoutParams(-2,-2):new LinearLayout.LayoutParams(0,-2,1);if(index++>0)lp.leftMargin=dp(8);if(count==1){button.setMinWidth(dp(96));button.setMaxWidth(dp(260));}
    footer.addView(button,lp);buttons.put(which,button);button.setOnClickListener(v->{DialogInterface.OnClickListener listener=data.clicks.get(which);dismiss();if(listener!=null)listener.onClick(this,which);});
   }
   panel.addView(footer,new LinearLayout.LayoutParams(-1,-2));
  }
  setContentView(panel);Window w=getWindow();if(w!=null){w.setBackgroundDrawableResource(android.R.color.transparent);w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);WindowManager.LayoutParams lp=w.getAttributes();lp.dimAmount=.58f;w.setAttributes(lp);w.clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM|WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE);w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);}
 }
 private boolean listMenu(){return data.items!=null&&data.custom==null&&data.message==null;}
 @Override public void show(){super.show();Window w=getWindow();if(w!=null){int width=getContext().getResources().getDisplayMetrics().widthPixels-dp(32);w.setLayout(Math.min(width,dp(listMenu()?320:480)),-2);if(data.anchor!=null&&data.anchor.isAttachedToWindow()){w.setGravity(Gravity.TOP|Gravity.RIGHT);WindowManager.LayoutParams lp=w.getAttributes();lp.x=dp(12);lp.y=anchorOffset();w.setAttributes(lp);}else w.setGravity(Gravity.CENTER);}}
 @Override public Button getButton(int which){return buttons.get(which);}
 static String icon(String label){return MenuIcons.kind(label);}

 public static final class Builder {
  final Context context;CharSequence title,message;View custom,anchor;CharSequence[] items;DialogInterface.OnClickListener itemClick;boolean cancelable=true, centered;final Map<Integer,CharSequence> labels=new HashMap<>();final Map<Integer,DialogInterface.OnClickListener> clicks=new HashMap<>();
  public Builder(Context c){context=c;}public Builder setTitle(CharSequence s){title=s;return this;}public Builder setMessage(CharSequence s){message=s;return this;}public Builder setView(View v){custom=v;return this;}public Builder setItems(CharSequence[] s,DialogInterface.OnClickListener l){items=s;itemClick=l;return this;}public Builder setCancelable(boolean b){cancelable=b;return this;}
  Builder button(int which,CharSequence label,DialogInterface.OnClickListener l){labels.put(which,label);clicks.put(which,l);return this;}
  public Builder setPositiveButton(CharSequence s,DialogInterface.OnClickListener l){return button(BUTTON_POSITIVE,s,l);}public Builder setNegativeButton(CharSequence s,DialogInterface.OnClickListener l){return button(BUTTON_NEGATIVE,s,l);}public Builder setNeutralButton(CharSequence s,DialogInterface.OnClickListener l){return button(BUTTON_NEUTRAL,s,l);}
  public Builder setCentered(){centered=true;return this;}
  public Builder setAnchor(View view){anchor=view;return this;}
  public GlDialog create(){return new GlDialog(this);}public GlDialog show(){GlDialog d=create();d.show();return d;}
 }
 /** Spinner-compatible control whose choices use the same framed menu. */
 public static final class Choice extends android.widget.TextView {
  CharSequence[] values=new CharSequence[0];int selected=0;Runnable selectionChanged;
  public void onSelectionChanged(Runnable callback){selectionChanged=callback;}
  public Choice(Context c){super(c);setTextColor(Ui.colors.link);setTextSize(14);int p=UiKit.dp(c,12);setPadding(p,UiKit.dp(c,10),p,UiKit.dp(c,10));setGravity(Gravity.CENTER_VERTICAL);setMinimumHeight(UiKit.dp(c,48));setMaxLines(3);UiKit.fieldFrame(this);setOnClickListener(v->{if(values.length>0)new Builder(getContext()).setTitle(tr("Выбрать")).setItems(values,(d,w)->setSelection(w)).show();});}
  public void setAdapter(android.widget.SpinnerAdapter adapter){values=new CharSequence[adapter.getCount()];for(int i=0;i<values.length;i++)values[i]=String.valueOf(adapter.getItem(i));setSelection(0);}
  public void setSelection(int index){selected=Math.max(0,Math.min(index,values.length-1));if(values.length>0)setText(values[selected]+"   ▾");if(selectionChanged!=null)selectionChanged.run();}
  public int getSelectedItemPosition(){return selected;}
 }
}
