UPDATE identity.users u
SET role = 'TRAVELER',
    provider_kind = NULL
FROM identity.agency_travelers t
WHERE u.id = t.id
  AND u.role = 'PROVIDER';

DELETE FROM provider.profiles p
WHERE p.user_id IN (SELECT id FROM identity.agency_travelers);