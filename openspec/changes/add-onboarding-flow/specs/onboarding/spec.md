# Spec Delta

## Purpose

Guides a new user through a short flow that collects the personal data needed to calculate their energy expenditure (sex, birthday, height, weight and activity level), one question at a time, and shows the answers on a summary page.

## ADDED Requirements

### Requirement: One question per step
The onboarding flow SHALL present its steps in this fixed order, one per page: sex, birthday, height, weight, activity level, summary. The flow SHALL start at the sex step.

#### Scenario: Flow starts at the first question
- **WHEN** the onboarding screen is opened
- **THEN** the sex question is shown
- **AND** no answer is selected or entered

#### Scenario: Steps follow the fixed order
- **GIVEN** the user gives a valid answer on every question step
- **WHEN** the user presses Next on each step in turn
- **THEN** the steps are shown in the order sex, birthday, height, weight, activity level, summary

### Requirement: Steps change only through the flow's controls
The user SHALL NOT be able to move between steps by swiping. The step SHALL change only through Next, back, or selecting an answer on the summary.

#### Scenario: Swiping does not change the step
- **GIVEN** the user is on the height step
- **WHEN** the user swipes horizontally
- **THEN** the height step remains shown

### Requirement: Next requires a valid answer
On each question step, Next SHALL be enabled only when the current step holds a valid answer. Pressing Next with a valid answer SHALL advance to the following step.

#### Scenario: Next is disabled without an answer
- **GIVEN** the user is on the sex step with nothing selected
- **THEN** Next is disabled

#### Scenario: Next is disabled for an invalid answer
- **GIVEN** the user is on the weight step
- **WHEN** the user enters `29.9`
- **THEN** Next is disabled

#### Scenario: Next advances with a valid answer
- **GIVEN** the user is on the height step
- **WHEN** the user enters `180` and presses Next
- **THEN** the weight step is shown

### Requirement: Back returns to the previous step
System back SHALL return to the previous step and keep every answer given so far. On the first step, back SHALL leave the default system behavior unchanged.

#### Scenario: Back keeps answers
- **GIVEN** the user entered `180` on the height step and is on the weight step
- **WHEN** the user presses system back
- **THEN** the height step is shown with `180` filled in

#### Scenario: Back on the first step
- **GIVEN** the user is on the sex step
- **WHEN** the user presses system back
- **THEN** the onboarding flow does not handle the back press

### Requirement: Progress indicator
Each question step SHALL show its position as "Step x of 5". The summary step SHALL NOT show a step position.

#### Scenario: Progress on a question step
- **WHEN** the birthday step is shown
- **THEN** "Step 2 of 5" is displayed

#### Scenario: No progress on the summary
- **WHEN** the summary step is shown
- **THEN** no step position is displayed

### Requirement: Sex question
The sex step SHALL offer exactly two options, Male and Female, and SHALL indicate that the answer is used for calculation. The answer is valid once one option is selected.

#### Scenario: Selecting an option
- **GIVEN** the user is on the sex step
- **WHEN** the user selects Female
- **THEN** Female is shown as selected
- **AND** Next is enabled

#### Scenario: Changing the selection
- **GIVEN** Female is selected
- **WHEN** the user selects Male
- **THEN** only Male is shown as selected

### Requirement: Birthday question
The birthday step SHALL let the user pick a calendar date. The answer is valid when the user's age on the current day is between 18 and 100 years inclusive. The picked date SHALL be kept exactly as picked, whatever the device's time zone.

#### Scenario: Youngest allowed age
- **GIVEN** today is 2026-12-23
- **WHEN** the user picks 2008-12-23
- **THEN** the answer is valid

#### Scenario: One day too young
- **GIVEN** today is 2026-12-23
- **WHEN** the user picks 2008-12-24
- **THEN** the answer is invalid

#### Scenario: Oldest allowed age
- **GIVEN** today is 2026-12-23
- **WHEN** the user picks 1925-12-24
- **THEN** the answer is valid

#### Scenario: Too old
- **GIVEN** today is 2026-12-23
- **WHEN** the user picks 1925-12-23
- **THEN** the answer is invalid

#### Scenario: Date stays the same across time zones
- **GIVEN** the device's time zone is behind UTC
- **WHEN** the user picks 1990-06-15
- **THEN** the selected birthday is 1990-06-15

#### Scenario: Picker opens on a sensible year
- **GIVEN** no birthday has been picked
- **WHEN** the user opens the date picker
- **THEN** the picker shows a date about 30 years before today
- **AND** dates outside the valid age range can't be selected

### Requirement: Height question
The height step SHALL accept a whole number of centimeters, at most 3 digits. The answer is valid when it is between 100 and 250 inclusive. An edit that would make the field hold anything else SHALL be rejected, and the field keeps its previous text.

#### Scenario: Height boundaries
- **WHEN** the user enters `99`, `100`, `250` or `251`
- **THEN** `100` and `250` are valid and `99` and `251` are invalid

#### Scenario: Non-digit input is rejected
- **GIVEN** the height field holds `18`
- **WHEN** the user's edit would change it to `18.`, `18,`, `-18`, ` 18`, `18a` or `18` followed by an emoji
- **THEN** the field still holds `18`

#### Scenario: Too many digits are rejected
- **GIVEN** the height field holds `180`
- **WHEN** the user's edit would change it to `1800` or to a pasted `99999999999`
- **THEN** the field still holds `180`

#### Scenario: Empty height
- **WHEN** the height field is empty
- **THEN** the answer is invalid

### Requirement: Weight question
The weight step SHALL accept kilograms as up to 3 digits, optionally followed by one `.` or `,` and at most one decimal digit. The answer is valid when it is between 30.0 and 300.0 inclusive. An edit that would make the field hold anything else SHALL be rejected, and the field keeps its previous text.

#### Scenario: Both decimal separators
- **WHEN** the user enters `72.5` or `72,5`
- **THEN** both are valid and represent 72.5 kg

#### Scenario: Whole kilograms
- **WHEN** the user enters `72`
- **THEN** the answer is valid and represents 72.0 kg

#### Scenario: Weight boundaries
- **WHEN** the user enters `29.9`, `30.0`, `300.0` or `300.1`
- **THEN** `30.0` and `300.0` are valid and `29.9` and `300.1` are invalid

#### Scenario: Second decimal is not accepted
- **GIVEN** the weight field holds `72.5`
- **WHEN** the user types another digit
- **THEN** the field still holds `72.5`

#### Scenario: Malformed weight is rejected
- **GIVEN** the weight field holds `72`
- **WHEN** the user's edit would change it to `-72`, `72..`, `72.,`, `.72`, `72a`, `7 2`, `72` followed by an emoji, or a pasted `99999999999`
- **THEN** the field still holds `72`

#### Scenario: Trailing separator is kept but not yet valid
- **GIVEN** the weight field holds `72`
- **WHEN** the user types `,`
- **THEN** the field holds `72,`
- **AND** the answer is invalid until a decimal digit is entered or the separator is removed

#### Scenario: Empty weight
- **WHEN** the weight field is empty
- **THEN** the answer is invalid

### Requirement: Activity level question
The activity level step SHALL offer exactly five options, each with a short description of the activity it means: sedentary, lightly active, moderately active, very active, extremely active. The answer is valid once one option is selected.

#### Scenario: Options and descriptions
- **WHEN** the activity level step is shown
- **THEN** five options are listed from sedentary to extremely active
- **AND** each option shows its description

#### Scenario: Selecting a level
- **WHEN** the user selects moderately active
- **THEN** moderately active is shown as selected
- **AND** Next is enabled

### Requirement: Summary of answers
The summary step SHALL list all five answers: sex, birthday, height in cm, weight in kg with one decimal, and activity level.

#### Scenario: Summary shows every answer
- **GIVEN** the user answered Male, 1990-06-15, `180`, `72,5` and moderately active
- **WHEN** the summary step is shown
- **THEN** it lists Male, the birthday 1990-06-15, 180 cm, 72.5 kg and moderately active

### Requirement: Edit an answer from the summary
Selecting an answer on the summary SHALL show that answer's question step with the current answer filled in. All other answers SHALL be kept.

#### Scenario: Edit weight from the summary
- **GIVEN** the summary step is shown
- **WHEN** the user selects the weight answer
- **THEN** the weight step is shown with the entered weight filled in
- **AND** every other answer is unchanged

### Requirement: Finish button
The summary step SHALL show a Finish button. In this version, pressing Finish SHALL NOT change the step, the answers, or the screen shown.

#### Scenario: Finish is shown
- **WHEN** the summary step is shown
- **THEN** a Finish button is displayed

#### Scenario: Finish has no effect yet
- **GIVEN** the summary step is shown
- **WHEN** the user presses Finish
- **THEN** the summary step remains shown with all answers unchanged

### Requirement: Answers survive configuration changes
Answers and the current step SHALL be kept when the device configuration changes, for example on rotation.

#### Scenario: Rotation keeps progress
- **GIVEN** the user is on the weight step with `72,5` entered
- **WHEN** the device is rotated
- **THEN** the weight step is shown with `72,5` entered
