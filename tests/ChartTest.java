package jp.pianopulse;

public final class ChartTest {
    static void verify(boolean condition) {
        if (!condition) throw new AssertionError();
    }
    public static void main(String[] args) {
        for(int song=0;song<3;song++) {
            Chart chart = new Chart(song);
            verify(chart.notes.size()>=40 && chart.end>Chart.LEAD);
            long at=0;
            int simultaneous=0;
            for(Chart.Note n:chart.notes) {
                verify(n.at>=at && n.key>=0 && n.key<12);
                if(n.at==at) simultaneous++;
                at=n.at;
                verify(chart.hit(n.key, n.at)==1);
            }
            verify((song==2)==(simultaneous>0));
            chart.advance(chart.end);
            verify(chart.missed==0 && chart.perfect==chart.notes.size());
            verify(chart.bestCombo==chart.notes.size() && chart.score()==100000 && chart.rank().equals("S"));
            Chart idle = new Chart(song);
            idle.advance(idle.end);
            verify(idle.missed==idle.notes.size() && idle.score()==0 && idle.rank().equals("D"));
        }
        Chart timing = new Chart(0);
        Chart.Note n = timing.notes.get(0);
        verify(timing.hit(n.key,n.at-156)==0);
        verify(timing.hit(11,n.at)==0);
        verify(timing.hit(n.key,n.at-155)==3);
        verify(timing.hit(n.key,n.at)==0);
        Chart.Note second=timing.notes.get(1);
        verify(timing.hit(second.key,second.at+100)==2);
        Chart.Note third=timing.notes.get(2);
        verify(timing.hit(third.key,third.at+55)==1);
        verify(timing.combo==3 && timing.bestCombo==3);
        Chart.Note fourth=timing.notes.get(3);
        verify(timing.advance(fourth.at+155)==0);
        verify(timing.advance(fourth.at+156)==1 && timing.combo==0 && timing.bestCombo==3);
        for(int i=0;i<7;i++)verify(Chart.keyAt((i+.5f)*100,700,.8f)==Chart.WHITE[i]);
        for(int i=0;i<5;i++) {
            verify(Chart.keyAt(Chart.BLACK_BOUNDARIES[i]*100,700,.1f)==Chart.BLACK[i]);
            verify(Chart.keyAt(Chart.BLACK_BOUNDARIES[i]*100,700,.9f)==Chart.WHITE[Chart.BLACK_BOUNDARIES[i]]);
        }
        verify(Chart.keyAt(-1,700,.8f)==-1 && Chart.keyAt(700,700,.8f)==-1 && Chart.keyAt(50,700,1)==-1);
        java.util.List<Chart.DetectedPitch> parsed=new java.util.ArrayList<>();
        parsed.add(new Chart.DetectedPitch(60,100));
        parsed.add(new Chart.DetectedPitch(64,320));
        parsed.add(new Chart.DetectedPitch(67,550));
        parsed.add(new Chart.DetectedPitch(72,850));
        parsed.add(new Chart.DetectedPitch(61,1090));
        Chart dynamic=new Chart(parsed,2200);
        verify(dynamic.notes.size()==5);
        verify(dynamic.notes.get(0).key==0 && dynamic.notes.get(0).at==Chart.LEAD+100);
        verify(dynamic.notes.get(1).key==4);
        verify(dynamic.notes.get(2).key==7);
        verify(dynamic.notes.get(3).key==0); // C5 folds to C4
        verify(dynamic.notes.get(4).key==1); // black key
        verify(dynamic.end>=Chart.LEAD+2200);
        for(Chart.Note detected:dynamic.notes)verify(dynamic.hit(detected.key,detected.at)==1);
        verify(dynamic.score()==100000 && dynamic.missed==0);
        boolean rejected=false;
        try{new Chart(new java.util.ArrayList<Chart.DetectedPitch>(),1000);}
        catch(IllegalArgumentException expected){rejected=true;}
        verify(rejected);
        System.out.println("PASS: 3 preset charts, imported pitch chart, piano mapping, score and hit windows");
    }
}
