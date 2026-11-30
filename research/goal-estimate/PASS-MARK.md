# Pass mark: which details should setup ask for?

Written before any NHANES outcome data was downloaded. At this point the only
things known about the outcome are the counts and range printed in CDC's
codebooks. Not edited afterwards. Any departure is listed in RESULTS.md.

## Question

Which of sex, birth year, height and weight should Water Break ask for, and what
daily drinks goal should follow?

## Sources read first-hand

- EFSA Journal 2010;8(3):1459, full text.
  - p. 37: recommendation targets a urine osmolarity of about 500 mosm/L.
  - p. 38, 6.6: for 500 mosm/L, urine volumes of 1.6 L (women) and 2.0 L (men),
    assumed to be provided by drinks; drinks "usually contribute up to 80%" of
    total water, giving 2.0 L and 2.5 L total.
  - p. 36: food is normally assumed to give 20 to 30%, drinks 70 to 80%.
  - p. 38, 6.7: the elderly get the same amounts as younger adults, because
    concentrating capacity and thirst decline with age.
  - p. 37, 6.3.2: 1 mL/kcal is national advice (France, Nordic, German-speaking
    countries), "slightly higher" for the elderly. EFSA reports it and does not
    base its adult amounts on it. Body height and weight do not enter either.
- Yamada et al., Science 2022;378:909, equation 1 (weight, sex, age, PAL,
  climate, altitude, HDI, athlete status). No height. Explains 47.1% of the
  variation. It is total turnover, not drinks, and is not offered as a guideline.
- HSE policy 2020, p. 37: 35 mL/kg at 18-60, 30 mL/kg over 60.

## Constants in the current formula

| Constant | Status |
|---|---|
| 1.6 L / 2.0 L minimum | Sourced: EFSA p. 38 |
| 500 mosm/L | Sourced: EFSA p. 37. Treating mOsm/kg as mosm/L is an assumption |
| 80% from drinks | Sourced as an upper figure ("up to 80%"; 70 to 80%): EFSA p. 36, 38 |
| PAL 1.6 | Sourced as the condition EFSA's amounts apply to: abstract |
| 1 mL/kcal | Assumption for this use: national advice, not EFSA's basis |
| Mifflin-St Jeor equation | Assumption: not checked at source in this study |
| 1.0-3.5 L display limits | Assumption: the app's own |

## Data

NHANES 2009-10 (fit) and 2011-12 (test): DEMO, BMX, DR1TOT, DR1IFF, DRXFCD,
UCOSMO, KIQ_U, RHQ.

- **Adults:** 18 or over, with a reliable day-1 recall (DR1DRSTZ = 1), positive
  day-1 dietary weight, measured height and weight, and URXOAV.
- **Excluded where recorded:** pregnant at exam (RIDEXPRG = 1), now breastfeeding
  (RHQ200 = 1), told of weak or failing kidneys (KIQ022 = 1), dialysis in the
  past year (KIQ025 = 1).
- **Drinks:** grams of moisture (DR1IMOIS) from beverage food codes, in mL. Codes
  starting 111, 113, 115, 116, 612, 641, 642, 743, 92, 93, 94, 95. Taken from the
  USDA coding scheme as I know it, and checked against DRXFCD descriptions.
- **Outcome:** URXOAV > 500.
- **Weight:** WTDRD1. **Design:** SDMVSTRA, SDMVPSU.

## Controls that must pass first

1. URXOAV valid and missing counts equal CDC's: 8,179 / 412 and 7,395 / 426.
   If not, stop.
2. Water food codes in DR1IFF agree with DR1_320Z (plain water). If not, stop.
3. Drinks alone must predict the outcome better than no predictor, in the test
   cycle, with a 95% interval excluding zero. If not, the method can't judge
   anything: report "cannot tell" and change nothing.

## Candidates

Scored without the app's display limits, rounded to 50 mL as the app does.

- **Flat-1:** 1,800 mL for everyone (midpoint of EFSA's two, an assumption).
- **Flat-sex:** 1,600 women, 2,000 men.
- **HSE:** 35 or 30 mL/kg by age.
- **Current:** the shipped formula with its minimum.
- **Current minus height / weight / birth year / sex:** the input replaced by its
  weighted 2009-10 mean (sex-specific for height and weight; for sex, the
  average of the two sex terms and 1,800 as the minimum).

## Score

One model per candidate, same two parameters, fitted on 2009-10 with survey
weights: logit P(URXOAV > 500) = a + b x ln((drinks + 100) / goal).
(The 100 mL handles people who report no drinks: an assumption.)

Score: weighted log loss in 2011-12. Intervals: 2,000 Rao-Wu cluster resamples
of both cycles, refitting each time, fixed seed. AUC is reported, not decisive.

## Rules

1. **An input stays** only if removing it worsens test log loss (95% interval of
   the difference excludes zero) AND it moves the goal by at least 100 mL for at
   least 25% of adults (weighted, test cycle). Removing = Current minus X.
2. **Sex, if a flat goal wins:** Flat-sex against Flat-1 by the same two tests.
3. **A formula beats Flat-sex** only if its test log loss is lower with a 95%
   interval excluding zero. If none does, ship flat.
4. If several beat flat, ship the one with fewest inputs whose loss is not worse
   than the best one's (interval of the difference includes zero).
5. **Age caution, set in advance.** Older kidneys concentrate urine less, so
   dilute urine in an older person is not proof of enough water (EFSA 6.7). No
   result may be used to set a goal below EFSA's amount for an older adult.

## Reported but not decisive

- The same drop-one test in a freely fitted model (drinks, sex, age, height,
  weight), to tell "the formula uses it badly" from "it carries nothing".
- Share above 500 among people who meet and who miss each goal.
- Weighted rank correlation of each goal with Yamada equation 1 (PAL 1.6, 20 C,
  50% humidity, sea level, high HDI, non-athlete), overall and within sex.
- Sensitivity: drinks by total grams; thresholds 400 and 600; additive shortfall
  (drinks - goal) instead of the log ratio.

## Limits known in advance

Association, not need. One recall day and one urine sample. US adults. The score
compares rankings and spacing of goals between people; because it fits its own
intercept, it can't say whether the overall level is right. EFSA supplies that.
