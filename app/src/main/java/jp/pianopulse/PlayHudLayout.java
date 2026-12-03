package jp.pianopulse;

/**
 * Pure, screen-independent measurement for the cinematic landscape HUD.
 * Coordinates are pixels matching Android Canvas and touch hitboxes.
 * One layout instance per frame avoids hand-tuned, colliding positions.
 */
final class PlayHudLayout {
    final float left,top,titleRight,panelBottom;
    final float statLeft,statRight,statBottom;
    final float pauseLeft,pauseTop,pauseRight,pauseBottom;
    final float railStart,railEnd,railY,elapsedTextX;
    final float titleTextX,titleWidth,ornamentRight;
    final float screenWidth,screenHeight;
    private PlayHudLayout(float w,float h,float dp,float margin,float fieldTop){
        if(w<=0||h<=0||dp<=0||fieldTop<=0)
            throw new IllegalArgumentException("Invalid HUD viewport");
        screenWidth=w;screenHeight=h;
        left=margin+4*dp;
        top=7*dp;
        float right=w-margin-2*dp;
        float pauseSize=Math.min(44*dp,Math.max(34*dp,fieldTop*.37f));
        pauseRight=right;
        pauseLeft=pauseRight-pauseSize;
        pauseTop=top+2*dp;
        pauseBottom=pauseTop+pauseSize;
        statRight=pauseLeft-13*dp;
        float rightSpace=Math.max(100*dp,statRight-w*.60f);
        statLeft=Math.max(w*.60f,statRight-Math.min(230*dp,rightSpace));
        statBottom=top+56*dp;
        railY=Math.max(63*dp,fieldTop-14*dp);
        panelBottom=Math.min(railY-8*dp,61*dp);
        titleRight=Math.min(w*.44f,left+415*dp);
        // Reserve a separate left ornament slot; the gold leaves must not
        // overlap the first characters of the song title or branding.
        ornamentRight=left+63*dp;
        titleTextX=left+70*dp;
        titleWidth=Math.max(0,titleRight-titleTextX-13*dp);
        railStart=w*.265f;
        railEnd=w*.735f;
        elapsedTextX=railEnd+11*dp;
    }
    static PlayHudLayout of(float w,float h,float dp,float margin,float fieldTop){
        return new PlayHudLayout(w,h,dp,margin,fieldTop);
    }
    float statusWidth(){return Math.max(0,statLeft-titleRight-15);}
    boolean safe(){
        return titleTextX>ornamentRight &&
            titleRight<statLeft &&
            pauseLeft>statRight &&
            left>=0 && top>=0 && pauseRight<=screenWidth &&
            railStart>left && railEnd<screenWidth &&
            railStart<railEnd &&
            panelBottom<railY &&
            statBottom<railY &&
            pauseBottom<railY &&
            titleWidth>44;
    }
}
