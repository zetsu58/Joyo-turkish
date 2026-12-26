-- Guard new hierarchy commission accruals at the database boundary.
-- NOT VALID avoids blocking deployment on historical rows; PostgreSQL still
-- enforces each constraint for new and updated rows.
ALTER TABLE "AgencyNetworkCommission"
  ADD CONSTRAINT "AgencyNetworkCommission_eligibleDiamonds_nonnegative"
  CHECK ("eligibleDiamonds" >= 0) NOT VALID;

ALTER TABLE "AgencyNetworkCommission"
  ADD CONSTRAINT "AgencyNetworkCommission_rateBps_range"
  CHECK ("rateBps" BETWEEN 0 AND 10000) NOT VALID;

ALTER TABLE "AgencyNetworkCommission"
  ADD CONSTRAINT "AgencyNetworkCommission_commissionDiamonds_nonnegative"
  CHECK ("commissionDiamonds" >= 0) NOT VALID;

ALTER TABLE "AgencyNetworkCommission"
  ADD CONSTRAINT "AgencyNetworkCommission_periodKey_format"
  CHECK ("periodKey" ~ '^20[0-9]{2}-(0[1-9]|1[0-2])$') NOT VALID;
