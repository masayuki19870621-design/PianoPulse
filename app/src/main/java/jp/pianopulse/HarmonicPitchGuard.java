package jp.pianopulse;

/**
 * Penalize suspected octave leakage in a harmonic template.
 * A strong lower fundamental can produce an apparent upper octave even
 * without a separately played upper note. Never invent additional pitches.
 */
final class HarmonicPitchGuard {
    private HarmonicPitchGuard(){}
    static double adjusted(double score,double fundamental,double lowerFundamental,
                           double lowerScore){
        if(score<=0||lowerScore<=0||lowerFundamental<=0)return score;
        // Stronger low note with comparable harmonic template: require
        // independent upper-octave energy to retain the candidate.
        if(lowerScore>score*.80 && fundamental<lowerFundamental*.58)
            return score*.48;
        return score;
    }
}
