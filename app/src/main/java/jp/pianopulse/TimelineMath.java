package jp.pianopulse;

/** Pure timeline geometry: no Android dependency, safe for unit testing. */
final class TimelineMath {
    private TimelineMath(){}
    static long clamp(long value,long min,long max){
        return Math.max(min,Math.min(max,value));
    }
    static long pageStart(long page,long windowMs,long songDurationMs){
        long max=Math.max(0,songDurationMs-windowMs);
        return clamp(page,0,max);
    }
    static float timeToX(long ms,long from,long windowMs,float left,float width){
        if(width<=0 || windowMs<=0)throw new IllegalArgumentException("invalid scale");
        return left+(ms-from)*width/(float)windowMs;
    }
    static long xToTime(float x,long from,long windowMs,float left,float width,
                        long durationMs,long snapMs){
        if(width<=0 || windowMs<=0 || durationMs<=0 || snapMs<=0)
            throw new IllegalArgumentException("invalid scale");
        double normalized=(x-left)/(double)width;
        long raw=from+Math.round(normalized*windowMs);
        long snapped=Math.round(raw/(double)snapMs)*snapMs;
        return clamp(snapped,0,durationMs-1);
    }
    static int yToKey(float y,float top,float height){
        if(height<=0)throw new IllegalArgumentException("invalid height");
        int lane=(int)Math.floor((y-top)*12/height);
        return Math.max(0,Math.min(11,11-lane));
    }
    static float keyToY(int key,float top,float height){
        if(key<0 || key>11 || height<=0)
            throw new IllegalArgumentException("invalid key");
        return top+(11-key+.5f)*height/12;
    }
}
