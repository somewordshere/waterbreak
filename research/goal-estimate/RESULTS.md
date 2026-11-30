# Results

**Decision under PASS-MARK.md: cannot tell. No change to any goal or question.**

Control 3 failed. Drinks alone did not predict urine osmolality above 500 in the
unseen cycle: gain 4.45 x 10^-3 in log loss, 95% interval [-1.17, 9.43]. The pass
mark said in advance that this means the method can't judge anything.

analyse.mjs still prints verdicts for rules 1 to 4 below that line. They are
**not decisions**.

## Controls

| Control | Result |
|---|---|
| 1. URXOAV counts match CDC | Passed: 8,179 / 412 and 7,395 / 426 exactly |
| 2. Plain water matches DR1_320Z | Passed: 99.5% of 9,623 and 100.0% of 8,389 to within 1 g |
| 3. Drinks beat no predictor | **Failed**: interval includes zero |

Control 2 first showed 93%. The cause was my check, not the drinks total: it had
counted flavoured water (2009-10) and water inside mixed drinks (2011-12) as plain
water. The drinks definition was not changed.

## Was the failure a bug? (posthoc.mjs, after the fact)

- A second implementation gives the same 4.45, interval [-1.51, 9.81].
- With the cycles swapped: 3.59 [-1.44, 6.14].
- An invented outcome with a true effect is detected (16.37 [9.51, 22.73]); with
  no effect it is not (-0.37 [-2.67, 0.77]).
- So the method works, but this sample (31 clusters per cycle) can't separate the
  real, weaker effect from zero.
- A likely reason: men and heavier adults drink more **and** have more
  concentrated urine, which hides the effect of drinks when nothing else is
  adjusted for. My control should have adjusted for that. It did not, and it
  can't be rewritten after seeing the answer.

## What was seen, with no authority to decide

x 10^-3 log loss in 2011-12.

| Removing from the current formula | Loss change (positive = hurts) | Goal moves 100 mL or more |
|---|---|---|
| Height | -0.19 [-0.47, 0.13] | 14.7% of adults |
| Weight | 3.46 [1.77, 5.15] | 64.9% |
| Birth year | 1.10 [0.62, 1.58] | 41.6% |
| Sex | 2.95 [1.86, 3.91] | 100% |

- Height's second column does not use urine data, so Control 3 does not touch it.
  Height fails that half of rule 1 (25% needed) by itself.
- Height also added nothing in the free model (0.72 [-1.76, 2.46]) or in any
  sensitivity run.
- HSE and the current formula both scored better than flat amounts, HSE best. A
  large part of HSE's lead can come from age and weight predicting urine
  concentration on their own. Older kidneys concentrate urine less, so this is
  not evidence that older adults need less (PASS-MARK rule 5).
- HSE gives 9.0% of over-60s a goal below EFSA's amount, and 15.0% of adults a
  goal outside the app's limits. Rule 5 would have blocked it unchanged.
- No goal separates people well: AUC 0.56 to 0.61. Of adults who met the flat
  amounts, 63.4% were still above 500, against 73.4% of those who missed them.
- 27.6% of adults get nothing but the EFSA minimum from the current formula.

## Second instrument: Yamada equation 1

Weighted rank correlation, all / men / women: Current 0.95 / 0.91 / 0.90; without
height 0.96 / 0.94 / 0.93; HSE 0.87 / 0.94 / 0.93; flat by sex 0.67 / - / -.
Yamada's equation uses weight, sex and age, not height. That makes a
height-free formula agree better almost by construction, so this is weak support.

## Where the earlier version was wrong

- "1 mL per kcal" was presented as if it were EFSA's basis. EFSA reports it as
  national advice and bases its amounts on 500 mosm/L and observed intakes.
- The formula lowers the goal with age. The national advice raises it, and EFSA
  keeps it level. The EFSA minimum limits the harm but doesn't cure it.
- D-A-CH's 1 mL/kcal is for total available water, which includes water the body
  makes. The formula treats it all as intake.
- EFSA's 80% is "up to". Its own range is 70 to 80%.
- EFSA's amounts were first taken from a review. At source they are the same.
- The unit tests compare the formula with itself.

## Range and who should get no number

- **Range, from EFSA's 70 to 80%:** about 1.4-1.6 L (women) and 1.75-2.0 L (men)
  of drinks. The lower figures are arithmetic from its total amounts, not amounts
  EFSA recommends.
- **No number:** under 18; pregnant or breastfeeding; kidney or heart disease, or
  any prescribed fluid limit; hot climates or heavy exercise (EFSA's amounts
  assume moderate temperature and activity). Over 78, the energy equation is
  outside the ages it was measured in. The app already withholds an estimate
  under 18 and shows the pregnancy and fluid-limit note.

## Not settled

Whether any formula beats the flat amounts. NHANES measured urine osmolality only
in these two cycles as far as I know, so a fair retest with an adjusted control
needs different data.

## Rerun

Download DEMO, BMX, DR1TOT, DR1IFF, DRXFCD, UCOSMO, KIQ_U and RHQ for 2009-10
(_F) and 2011-12 (_G) from wwwn.cdc.gov into one folder, check data.sha256, then:

    node load.mjs <folder>
    node analyse.mjs <folder> 2000
    node posthoc.mjs <folder>

PASS-MARK.sha256 is the hash taken before the data was downloaded. Run outputs
are in output.txt and posthoc-output.txt.

No departures from PASS-MARK.md. Control 2's check was clarified as above.
