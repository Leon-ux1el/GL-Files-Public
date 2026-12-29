package com.gl.files;
import static com.gl.files.Ui.tr;
import android.content.*;import android.content.res.ColorStateList;import android.graphics.*;import android.graphics.drawable.*;import android.view.*;import android.widget.*;
/** Shared, restrained surfaces: one panel, aligned rows, predictable touch targets. */
final class UiKit {
 static int dp(Context c,float value){return Math.round(c.getResources().getDisplayMetrics().density*value);}
 static LinearLayout panel(Context c){
  LinearLayout panel=new LinearLayout(c);panel.setOrientation(LinearLayout.VERTICAL);
  GradientDrawable shape=new GradientDrawable();shape.setColor(Ui.colors.surface);shape.setCornerRadius(dp(c,16));shape.setStroke(Math.max(1,dp(c,1)),(Ui.colors.accent&0xffffff)|(Ui.colors.light?0x33000000:0x28000000));panel.setBackground(shape);return panel;
 }
 static void rowTouch(View row){
  row.setOnTouchListener(null);
  GradientDrawable shape=new GradientDrawable();shape.setColor(Color.TRANSPARENT);shape.setCornerRadius(dp(row.getContext(),8));
  row.setBackground(new RippleDrawable(ColorStateList.valueOf((Ui.colors.accent&0xffffff)|0x24000000),shape,null));row.setMinimumHeight(dp(row.getContext(),48));
 }
 static View divider(Context c){View line=new View(c);line.setBackgroundColor((Ui.colors.accent&0xffffff)|(Ui.colors.light?0x22000000:0x19000000));return line;}
 static LinearLayout action(Context c,String label,String icon,Runnable click){
  LinearLayout row=new LinearLayout(c);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(c,12),dp(c,9),dp(c,12),dp(c,9));rowTouch(row);
  row.addView(new Art.Icon(c,icon,Ui.colors.accent),new LinearLayout.LayoutParams(dp(c,22),dp(c,22)));
  TextView text=new TextView(c);text.setText(label);text.setTextSize(14);text.setTextColor(Ui.colors.link);text.setPadding(dp(c,12),0,dp(c,8),0);text.setMaxLines(3);row.addView(text,new LinearLayout.LayoutParams(0,-2,1));
  Art.Icon chevron=new Art.Icon(c,"forward",Ui.colors.muted);row.addView(chevron,new LinearLayout.LayoutParams(dp(c,14),dp(c,14)));
  row.setOnClickListener(v->click.run());return row;
 }
 static TextView button(Context c,String label,Runnable click){
  TextView view=new TextView(c);view.setText(label);view.setTextSize(13);view.setGravity(Gravity.CENTER);view.setMaxLines(3);view.setPadding(dp(c,14),dp(c,8),dp(c,14),dp(c,8));view.setMinimumHeight(dp(c,44));
  primary(view);view.setFocusable(true);view.setOnClickListener(v->click.run());
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.topMargin=dp(c,4);lp.bottomMargin=dp(c,4);view.setLayoutParams(lp);return view;
 }
 static void primary(TextView view){
  Context c=view.getContext();view.setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{}},new int[]{Ui.colors.muted,Ui.colors.link}));
  GradientDrawable shape=new GradientDrawable();shape.setCornerRadius(dp(c,10));shape.setColor((Ui.colors.accent&0xffffff)|0x14000000);shape.setStroke(Math.max(1,dp(c,1)),(Ui.colors.accent&0xffffff)|0x55000000);
  view.setOnTouchListener(null);view.setBackground(new RippleDrawable(ColorStateList.valueOf((Ui.colors.accent&0xffffff)|0x28000000),shape,null));
 }
 static TextView command(Context c,String label,Runnable click){return command(c,label,MenuIcons.kind(label),click);}
 static TextView command(Context c,String label,String icon,Runnable click){
  TextView view=new TextView(c);view.setText(label);view.setTextSize(14);view.setTextColor(Ui.colors.link);view.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);view.setMaxLines(3);view.setPadding(dp(c,12),dp(c,8),dp(c,12),dp(c,8));rowTouch(view);
  android.graphics.drawable.Drawable symbol=Art.drawable(c,icon,Ui.colors.accent);symbol.setBounds(0,0,dp(c,22),dp(c,22));view.setCompoundDrawablesRelative(symbol,null,null,null);view.setCompoundDrawablePadding(dp(c,12));
  view.setFocusable(true);view.setOnClickListener(v->click.run());view.setLayoutParams(new LinearLayout.LayoutParams(-1,-2));return view;
 }
 static void addCommand(LinearLayout panel,View command){
  Context c=panel.getContext();if(panel.getChildCount()>0){LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(-1,Math.max(1,dp(c,.5f)));line.leftMargin=dp(c,46);line.rightMargin=dp(c,12);panel.addView(divider(c),line);}
  panel.addView(command,new LinearLayout.LayoutParams(-1,-2));
 }
 static void addPanel(LinearLayout parent,View panel){
  Context c=parent.getContext();LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(Math.min(dp(c,480),c.getResources().getDisplayMetrics().widthPixels-dp(c,32)),-2);lp.gravity=Gravity.CENTER_HORIZONTAL;lp.topMargin=dp(c,8);lp.bottomMargin=dp(c,8);parent.addView(panel,lp);
 }
 static LinearLayout commands(Context c){LinearLayout panel=panel(c);panel.setPadding(dp(c,4),dp(c,4),dp(c,4),dp(c,4));return panel;}
 static LinearLayout toolbar(Context c,TextView... buttons){
  LinearLayout panel=commands(c);panel.setOrientation(LinearLayout.HORIZONTAL);panel.setGravity(Gravity.CENTER_VERTICAL);
  for(TextView button:buttons){rowTouch(button);button.setTextSize(12);button.setGravity(Gravity.CENTER);button.setMaxLines(3);button.setPadding(dp(c,6),dp(c,6),dp(c,6),dp(c,6));button.setMinimumWidth(0);button.setMinimumHeight(dp(c,56));panel.addView(button,new LinearLayout.LayoutParams(0,-2,1));}
  return panel;
 }
 static TextView tool(Context c,String label,String icon,Runnable click){
  TextView view=button(c,label,click);android.graphics.drawable.Drawable symbol=Art.drawable(c,icon,Ui.colors.accent);symbol.setBounds(0,0,dp(c,20),dp(c,20));view.setCompoundDrawables(null,symbol,null,null);view.setCompoundDrawablePadding(dp(c,4));return view;
 }
 static void fieldFrame(View view){
  Context c=view.getContext();StateListDrawable states=new StateListDrawable();
  int[][] keys={new int[]{-android.R.attr.state_enabled},new int[]{android.R.attr.state_focused},new int[]{}};
  int[] colors={(Ui.colors.accent&0xffffff)|0x22000000,Ui.colors.accent,(Ui.colors.accent&0xffffff)|0x55000000};
  for(int i=0;i<keys.length;i++){GradientDrawable shape=new GradientDrawable();shape.setColor(Color.TRANSPARENT);shape.setCornerRadius(dp(c,10));shape.setStroke(Math.max(1,dp(c,1)),colors[i]);states.addState(keys[i],shape);}
  view.setOnTouchListener(null);view.setBackground(states);
 }

 static void input(EditText field){
  Context c=field.getContext();field.setTextSize(14);field.setTextColor(Ui.colors.text);field.setHintTextColor(Ui.colors.muted);field.setMinimumHeight(dp(c,48));field.setPadding(dp(c,12),dp(c,10),dp(c,12),dp(c,10));fieldFrame(field);
 }
 static void styleForm(View view){
  if(view instanceof EditText){input((EditText)view);ViewGroup.LayoutParams raw=view.getLayoutParams();if(raw instanceof LinearLayout.LayoutParams){LinearLayout.LayoutParams lp=(LinearLayout.LayoutParams)raw;lp.topMargin=dp(view.getContext(),4);lp.bottomMargin=dp(view.getContext(),6);view.setLayoutParams(lp);}}
  else if(view instanceof CompoundButton){TextView text=(TextView)view;text.setTextSize(13);text.setTextColor(Ui.colors.text);text.setMinimumHeight(dp(view.getContext(),48));}
  else if(view instanceof ViewGroup){ViewGroup group=(ViewGroup)view;for(int i=0;i<group.getChildCount();i++)styleForm(group.getChildAt(i));}
 }
 static void field(EditText field){
  input(field);field.setSingleLine(true);
 }
}
