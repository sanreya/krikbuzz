-- Review and run manually against the existing public schema.
-- Adds only the columns needed by match setup. Existing rows remain unchanged.
BEGIN;

ALTER TABLE public.matches
    ADD COLUMN IF NOT EXISTS toss_winner_team_id BIGINT REFERENCES public.teams(id),
    ADD COLUMN IF NOT EXISTS toss_decision VARCHAR(10)
        CHECK (toss_decision IN ('BAT', 'BOWL')),
    ADD COLUMN IF NOT EXISTS overs_per_innings INTEGER CHECK (overs_per_innings > 0),
    ADD COLUMN IF NOT EXISTS current_innings_number INTEGER CHECK (current_innings_number > 0);

ALTER TABLE public.innings
    ADD COLUMN IF NOT EXISTS striker_id BIGINT REFERENCES public.players(id),
    ADD COLUMN IF NOT EXISTS non_striker_id BIGINT REFERENCES public.players(id),
    ADD COLUMN IF NOT EXISTS current_bowler_id BIGINT REFERENCES public.players(id);

ALTER TABLE public.overs
    ADD COLUMN IF NOT EXISTS bowler_id BIGINT REFERENCES public.players(id);

COMMIT;
