-- Built-in identities survive exercise renames. Custom entries in the reviewed plan use their unique names.
update exercises
set estimated_seconds_per_set = 60
where tracking_mode <> 'CARDIO' and (
    built_in_image_key in (
        'all-fours-rotation', 'behind-the-back-chest-stretch', 'childs-pose-stretch', 'cross-body-shoulder-stretch',
        'floor-sit-to-stand-without-hands', 'knee-to-chest-stretch', 'kneeling-hip-flexor-stretch', 'lying-spinal-twist',
        'lying-straight-leg-hold', 'overhead-triceps-stretch', 'seated-90-90-hip-stretch', 'standing-forward-fold',
        'supine-knees-side-to-side', 'table-hamstring-stretch', 'table-supported-shoulder-stretch', 'wall-calf-stretch',
        'wrist-extensor-stretch'
    ) or (built_in_image_key is null and name in (
        'Deep squat hold', 'Double knee-to-chest circles', 'Side jackknife crunches — left', 'Side jackknife crunches — right',
        'Side plank hip dips — left', 'Side plank hip dips — right', 'Side plank — left', 'Side plank — right', 'Supine lower-back press'
    ))
);

update exercises
set estimated_seconds_per_set = 90
where tracking_mode <> 'CARDIO' and (
    built_in_image_key in (
        'abdominal-crunch', 'band-pull-aparts', 'dumbbell-curl', 'lateral-shoulder-raise',
        'plank', 'resistance-band-shoulder-pass-through', 'wall-sit'
    ) or (built_in_image_key is null and name = 'Prone press-up')
);

update exercises
set estimated_seconds_per_set = 120
where tracking_mode <> 'CARDIO' and (
    built_in_image_key in (
        'banded-hip-abduction', 'box-step-up', 'cat-cow', 'dead-bug', 'hip-thrust', 'overhead-press', 'pull-up',
        'push-up', 'roman-chair-back-extension', 'suspension-chest-press', 'weighted-dip'
    ) or (built_in_image_key is null and name in ('Alternating side lunges', 'World''s Greatest Stretch'))
);

update exercises set estimated_seconds_per_set = 150 where built_in_image_key = 'dumbbell-walking-lunges' and tracking_mode <> 'CARDIO';
update exercises set estimated_seconds_per_set = 180 where built_in_image_key = 'mcgill-big-three' and tracking_mode <> 'CARDIO';
