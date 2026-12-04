#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
javac --release 8 -encoding UTF-8 -d "$OUT" \
  app/src/main/java/jp/pianopulse/Chart.java \
  app/src/main/java/jp/pianopulse/FlagshipSong.java \
  app/src/main/java/jp/pianopulse/PracticeRange.java \
  app/src/main/java/jp/pianopulse/PracticeTempo.java \
  app/src/main/java/jp/pianopulse/PerformanceGoals.java \
  app/src/main/java/jp/pianopulse/AudioBalance.java \
  app/src/main/java/jp/pianopulse/ImportedPerformanceMix.java \
  app/src/main/java/jp/pianopulse/PerformanceFeedback.java \
  app/src/main/java/jp/pianopulse/PianoKeys.java \
  app/src/main/java/jp/pianopulse/KeyboardViewport.java \
  app/src/main/java/jp/pianopulse/TabletLayout.java \
  app/src/main/java/jp/pianopulse/VisualMotion.java \
  app/src/main/java/jp/pianopulse/RhythmMotion.java \
  app/src/main/java/jp/pianopulse/ScreenTransition.java \
  app/src/main/java/jp/pianopulse/ResultPresentation.java \
  app/src/main/java/jp/pianopulse/RenderQualityGate.java \
  app/src/main/java/jp/pianopulse/ArtPackValidator.java \
  app/src/main/java/jp/pianopulse/FrameTimingStats.java \
  app/src/main/java/jp/pianopulse/StageSettings.java \
  app/src/main/java/jp/pianopulse/HudMetrics.java \
  app/src/main/java/jp/pianopulse/PlayHudLayout.java \
  app/src/main/java/jp/pianopulse/PlayfieldScale.java \
  app/src/main/java/jp/pianopulse/PlaybackTimeline.java \
  app/src/main/java/jp/pianopulse/MediaImportPolicy.java \
  app/src/main/java/jp/pianopulse/ImportCancellation.java \
  app/src/main/java/jp/pianopulse/AudioCalibration.java \
  app/src/main/java/jp/pianopulse/ImportedChartBuilder.java \
  app/src/main/java/jp/pianopulse/MelodyLeadSelector.java \
  app/src/main/java/jp/pianopulse/EditableChart.java \
  app/src/main/java/jp/pianopulse/ExternalMelodyPack.java \
  app/src/main/java/jp/pianopulse/BackupCodec.java \
  app/src/main/java/jp/pianopulse/WaveformEnvelope.java \
  app/src/main/java/jp/pianopulse/TimelineMath.java \
  app/src/main/java/jp/pianopulse/AudioEventExtractor.java \
  app/src/main/java/jp/pianopulse/PianoMelodyExtractor.java \
  app/src/main/java/jp/pianopulse/MelodyOnlyFilter.java \
  app/src/main/java/jp/pianopulse/SourceLoudness.java \
  app/src/main/java/jp/pianopulse/HarmonicPitchGuard.java \
  app/src/main/java/jp/pianopulse/SampleLoadTracker.java \
  tests/ChartTest.java tests/StageSettingsTest.java tests/GestureTest.java \
  tests/PlaybackTimelineTest.java tests/ImportedAnalysisTest.java \
  tests/EditableChartTest.java tests/TimelineEditorTest.java tests/TwoOctaveTest.java \
  tests/KeyboardViewportTest.java tests/AudioRobustnessTest.java tests/VisualMotionTest.java tests/ArtPackValidatorTest.java tests/FrameTimingStatsTest.java tests/VisualQualityTest.java tests/TabletLayoutTest.java tests/ResultPresentationTest.java tests/RhythmMotionTest.java tests/BackupCodecTest.java tests/AudioCalibrationTest.java tests/HudMetricsTest.java tests/PlayfieldDesignTest.java tests/PlayHudLayoutTest.java tests/PlayfieldScaleTest.java \
  tests/SampleLoadTrackerTest.java tests/MusicalChartQualityTest.java \
  tests/MediaImportPolicyTest.java tests/ImportCancellationTest.java tests/MelodyLeadSelectorTest.java tests/DifficultyLadderTest.java tests/PianoMelodyExtractorTest.java tests/MelodyOnlyFilterTest.java tests/SourceLoudnessTest.java tests/ExternalMelodyPackTest.java \
  tests/FlagshipSongTest.java tests/PerformanceGoalsTest.java \
  tests/PracticeRangeTest.java tests/PracticeTempoTest.java \
  tests/AudioBalanceTest.java tests/ImportedPerformanceMixTest.java tests/PerformanceFeedbackTest.java
java -cp "$OUT" jp.pianopulse.ChartTest
java -cp "$OUT" jp.pianopulse.StageSettingsTest
java -cp "$OUT" jp.pianopulse.GestureTest
java -cp "$OUT" jp.pianopulse.PlaybackTimelineTest
java -cp "$OUT" jp.pianopulse.ImportedAnalysisTest
java -cp "$OUT" jp.pianopulse.PianoMelodyExtractorTest
java -cp "$OUT" jp.pianopulse.MelodyOnlyFilterTest
java -cp "$OUT" jp.pianopulse.SourceLoudnessTest
java -cp "$OUT" jp.pianopulse.EditableChartTest
java -cp "$OUT" jp.pianopulse.ExternalMelodyPackTest
java -cp "$OUT" jp.pianopulse.TimelineEditorTest
java -cp "$OUT" jp.pianopulse.TwoOctaveTest
java -cp "$OUT" jp.pianopulse.KeyboardViewportTest
java -cp "$OUT" jp.pianopulse.AudioRobustnessTest
java -cp "$OUT" jp.pianopulse.VisualMotionTest
java -cp "$OUT" jp.pianopulse.ArtPackValidatorTest
java -cp "$OUT" jp.pianopulse.FrameTimingStatsTest
java -cp "$OUT" jp.pianopulse.VisualQualityTest
java -cp "$OUT" jp.pianopulse.TabletLayoutTest
java -cp "$OUT" jp.pianopulse.ResultPresentationTest
java -cp "$OUT" jp.pianopulse.RhythmMotionTest
java -cp "$OUT" jp.pianopulse.BackupCodecTest
java -cp "$OUT" jp.pianopulse.AudioCalibrationTest
java -cp "$OUT" jp.pianopulse.HudMetricsTest
java -cp "$OUT" jp.pianopulse.PlayfieldDesignTest
java -cp "$OUT" jp.pianopulse.PlayHudLayoutTest
java -cp "$OUT" jp.pianopulse.PlayfieldScaleTest
java -cp "$OUT" jp.pianopulse.SampleLoadTrackerTest
java -cp "$OUT" jp.pianopulse.MusicalChartQualityTest
java -cp "$OUT" jp.pianopulse.MelodyLeadSelectorTest
java -cp "$OUT" jp.pianopulse.DifficultyLadderTest
java -cp "$OUT" jp.pianopulse.FlagshipSongTest
java -cp "$OUT" jp.pianopulse.PerformanceGoalsTest
java -cp "$OUT" jp.pianopulse.AudioBalanceTest
java -cp "$OUT" jp.pianopulse.ImportedPerformanceMixTest
java -cp "$OUT" jp.pianopulse.PerformanceFeedbackTest
java -cp "$OUT" jp.pianopulse.PracticeRangeTest
java -cp "$OUT" jp.pianopulse.PracticeTempoTest

java -cp "$OUT" jp.pianopulse.MediaImportPolicyTest
java -cp "$OUT" jp.pianopulse.ImportCancellationTest
