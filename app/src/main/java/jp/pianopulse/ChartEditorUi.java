package jp.pianopulse;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.util.Locale;
import java.io.File;

/**
 * Small, paged, touch-friendly editor for imported charts.
 * All edits are validated by EditableChart before being persisted.
 * The chart and music stay on the device.
 */
final class ChartEditorUi {
    private static final int PAGE_SIZE=12;
    private static final String[] TYPES={"TAP","HOLD","SLIDE"};
    private final Activity activity;
    private final EditableChart chart;
    private final String difficulty;
    private final float[] waveform;
    private final File audioFile;
    private final Runnable onSave,onPlay,onBack,onReset;

    ChartEditorUi(Activity activity,EditableChart chart,String difficulty,float[] waveform,
                  File audioFile,Runnable onSave,Runnable onPlay,Runnable onBack,Runnable onReset) {
        this.activity=activity;
        this.chart=chart;
        this.difficulty=difficulty;
        this.waveform=waveform;
        this.audioFile=audioFile;
        this.onSave=onSave;
        this.onPlay=onPlay;
        this.onBack=onBack;
        this.onReset=onReset;
    }
    private String[] noteLabels(){
        String[] labels=new String[chart.keyCount()];
        for(int i=0;i<labels.length;i++)
            labels[i]=chart.keyCount()==24?PianoKeys.label(i):Chart.NAMES[i];
        return labels;
    }
    private int px(int dp){return Math.round(dp*activity.getResources().getDisplayMetrics().density);}
    private String describe(EditableChart.Event n,int index){
        String text=String.format(Locale.US,"%03d   %6.2fs   %s   %s",
            index+1,n.atMs/1000.0,
            chart.keyCount()==24?PianoKeys.label(n.key):Chart.NAMES[n.key],TYPES[n.type]);
        if(n.type!=Chart.Note.TAP)
            text+=String.format(Locale.US,"  %.2fs",n.lengthMs/1000.0);
        if(n.type==Chart.Note.SLIDE)text+=" → "+Chart.NAMES[n.targetKey];
        return text;
    }
    void showChooser(){
        new AlertDialog.Builder(activity).setTitle("譜面を編集 / "+difficulty)
            .setItems(new String[]{"波形タイムラインで直接移動","一覧で数値・種類・長さを編集"},
                (dialog,index)->{
                    if(index==0)showTimeline();
                    else showPage(0);
                })
            .setNegativeButton("プレビューへ",(dialog,index)->onBack.run())
            .show();
    }
    private Button control(String label,Runnable action){
        Button button=new Button(activity);
        button.setText(label);
        button.setTextSize(12);
        button.setAllCaps(false);
        button.setOnClickListener(view->action.run());
        return button;
    }
    void showTimeline(){
        LinearLayout outer=new LinearLayout(activity);
        outer.setOrientation(LinearLayout.VERTICAL);
        outer.setPadding(px(8),px(3),px(8),0);
        TextView help=new TextView(activity);
        help.setText("音符を長押しせず、そのまま左右に動かすと時刻、上下に動かすと音階を変更できます。");
        help.setTextSize(12);
        outer.addView(help);
        TextView info=new TextView(activity);
        info.setTextSize(12);
        info.setPadding(px(4),px(4),0,px(4));
        final WaveformTimelineView view=new WaveformTimelineView(activity,chart,waveform,
            new WaveformTimelineView.OnChange(){
                @Override public void onSaved(){onSave.run();}
                @Override public void onSelected(String label){info.setText(label);}
            });
        LinearLayout actions=new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        final EditorAudioPreview[] preview=new EditorAudioPreview[1];
        actions.addView(control("◀",()->{
            if(preview[0]!=null)preview[0].resetSection();
            view.shift(-1);
        }),
            new LinearLayout.LayoutParams(0,px(44),1));
        actions.addView(control("▶",()->{
            if(preview[0]!=null)preview[0].resetSection();
            view.shift(1);
        }),
            new LinearLayout.LayoutParams(0,px(44),1));
        actions.addView(control("＋拡大",()->{
            if(preview[0]!=null)preview[0].resetSection();
            view.zoom(true);
        }),
            new LinearLayout.LayoutParams(0,px(44),2));
        actions.addView(control("－縮小",()->{
            if(preview[0]!=null)preview[0].resetSection();
            view.zoom(false);
        }),
            new LinearLayout.LayoutParams(0,px(44),2));
        outer.addView(actions);
        final Button playButton=control("▶ 表示区間を試聴",()->{
            if(preview[0]!=null)preview[0].playOrPause(view.pageStart(),view.windowMs());
        });
        playButton.setEnabled(false);
        outer.addView(playButton,new LinearLayout.LayoutParams(-1,px(45)));
        int screen=activity.getResources().getDisplayMetrics().heightPixels;
        int height=Math.max(px(230),Math.min(px(415),(int)(screen*.48f)));
        outer.addView(view,new LinearLayout.LayoutParams(-1,height));
        outer.addView(info);
        AlertDialog dialog=new AlertDialog.Builder(activity)
            .setTitle("波形編集 / "+difficulty)
            .setView(outer)
            .setPositiveButton("この譜面で演奏",(d,w)->onPlay.run())
            .setNeutralButton("一覧編集",(d,w)->showPage(0))
            .setNegativeButton("プレビュー",(d,w)->onBack.run())
            .create();
        dialog.setOnDismissListener(d->{
            if(preview[0]!=null){preview[0].release();preview[0]=null;}
        });
        dialog.show();
        view.announceViewport();
        if(audioFile!=null){
            try{
                preview[0]=new EditorAudioPreview(audioFile,
                    new EditorAudioPreview.Listener(){
                        @Override public void onReady(boolean ready,String status){
                            playButton.setEnabled(ready);
                            info.setText(status);
                        }
                        @Override public void onPosition(long ms,boolean playing){
                            view.setPlaybackMs(ms);
                            playButton.setText(playing?"Ⅱ 一時停止":"▶ 表示区間を試聴");
                        }
                    });
            }catch(Exception error){
                info.setText("この音源は試聴できません: "+error.getMessage());
            }
        }
    }

    void showPage(int requestedPage){
        if(chart.count()<=0){onBack.run();return;}
        int maxPage=(chart.count()-1)/PAGE_SIZE;
        final int page=Math.max(0,Math.min(requestedPage,maxPage));
        final int first=page*PAGE_SIZE;
        final int count=Math.min(PAGE_SIZE,chart.count()-first);
        final int moreBefore=page>0?1:0;
        final int moreAfter=page<maxPage?1:0;
        String[] items=new String[count+moreBefore+moreAfter+1];
        int j=0;
        if(moreBefore!=0)items[j++]="▲ 前の12ノーツ";
        for(int i=0;i<count;i++)items[j++]=describe(chart.get(first+i),first+i);
        if(moreAfter!=0)items[j++]="▼ 次の12ノーツ";
        items[j]="↺ 自動生成譜面に戻す";
        new AlertDialog.Builder(activity)
            .setTitle("譜面編集 "+difficulty+"  "+(page+1)+"/"+(maxPage+1)+
                "  ("+chart.count()+"音)")
            .setItems(items,(d,position)->{
                if(moreBefore!=0 && position==0){showPage(page-1);return;}
                if(moreAfter!=0 && position==moreBefore+count){showPage(page+1);return;}
                if(position==items.length-1){onReset.run();return;}
                int index=first+position-moreBefore;
                showNoteForm(index,page);
            })
            .setNeutralButton("＋ ノーツ追加",(d,w)->showNoteForm(-1,page))
            .setPositiveButton("この譜面で演奏",(d,w)->onPlay.run())
            .setNegativeButton("プレビューへ",(d,w)->onBack.run())
            .show();
    }
    private void addLabel(LinearLayout content,String title){
        TextView label=new TextView(activity);
        label.setText(title);
        label.setTextSize(14f);
        label.setPadding(0,px(12),0,px(2));
        content.addView(label);
    }
    private EditText number(LinearLayout content,String label,long value){
        addLabel(content,label);
        EditText input=new EditText(activity);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setSingleLine(true);
        input.setText(String.valueOf(value));
        content.addView(input,new LinearLayout.LayoutParams(-1,px(46)));
        return input;
    }
    private Spinner choice(LinearLayout content,String label,String[] options,int selected){
        addLabel(content,label);
        Spinner spinner=new Spinner(activity);
        ArrayAdapter<String> adapter=new ArrayAdapter<>(activity,
            android.R.layout.simple_spinner_dropdown_item,options);
        spinner.setAdapter(adapter);
        spinner.setSelection(selected);
        content.addView(spinner,new LinearLayout.LayoutParams(-1,px(48)));
        return spinner;
    }
    private void showError(String message){
        Toast.makeText(activity,message,Toast.LENGTH_LONG).show();
    }
    private void showNoteForm(int index,int previousPage){
        final boolean adding=index<0;
        EditableChart.Event original=adding?
            new EditableChart.Event(0,Math.min(1000,chart.duration()-1),
                Chart.Note.TAP,0,0):chart.get(index);
        ScrollView scroll=new ScrollView(activity);
        LinearLayout content=new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(px(20),px(3),px(20),px(12));
        scroll.addView(content);
        EditText time=number(content,"原曲の時刻（ミリ秒）",original.atMs);
        Spinner key=choice(content,"押す鍵盤",noteLabels(),original.key);
        Spinner type=choice(content,"ノーツ種類",TYPES,original.type);
        EditText duration=number(content,"長さ（ミリ秒・TAPは無視）",
            original.type==Chart.Note.TAP?600:original.lengthMs);
        Spinner target=choice(content,"SLIDEの終点鍵盤",noteLabels(),
            original.type==Chart.Note.SLIDE?original.targetKey:(original.key+2)%chart.keyCount());
        AlertDialog.Builder builder=new AlertDialog.Builder(activity)
            .setTitle(adding?"ノーツを追加":"ノーツを修正 #"+(index+1))
            .setView(scroll)
            .setPositiveButton("保存",null)
            .setNegativeButton("戻る",(d,w)->showPage(previousPage));
        if(!adding)builder.setNeutralButton("削除",(d,w)->{
            try {
                chart.delete(index);onSave.run();
            }catch(IllegalArgumentException error){showError(error.getMessage());}
            showPage(previousPage);
        });
        AlertDialog dialog=builder.create();
        dialog.setOnShowListener(v->dialog.getButton(DialogInterface.BUTTON_POSITIVE)
            .setOnClickListener(button->{
                try{
                    long at=Long.parseLong(time.getText().toString().trim());
                    int selected=(int)type.getSelectedItemId();
                    long length=selected==Chart.Note.TAP?0:
                        Long.parseLong(duration.getText().toString().trim());
                    int k=(int)key.getSelectedItemId();
                    int dest=selected==Chart.Note.SLIDE?
                        (int)target.getSelectedItemId():k;
                    EditableChart.Event updated=new EditableChart.Event(k,at,selected,length,dest);
                    if(adding)chart.add(updated);
                    else chart.replace(index,updated);
                    onSave.run();
                    dialog.dismiss();
                    showPage(adding?(chart.count()-1)/PAGE_SIZE:previousPage);
                }catch(NumberFormatException error){
                    showError("時刻と長さは半角の整数（ms）で入力してください。");
                }catch(IllegalArgumentException error){
                    showError(error.getMessage());
                }
            }));
        dialog.show();
    }
}
