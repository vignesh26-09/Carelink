-- Supply the existing illustrative sample images through directory metadata.
UPDATE hospitals SET images=jsonb_build_array('/assets/hospitals/harbor.jpg') WHERE id='harbor' AND images='[]'::jsonb;
UPDATE hospitals SET images=jsonb_build_array('/assets/hospitals/lakeside.jpg') WHERE id='lakeside' AND images='[]'::jsonb;
UPDATE hospitals SET images=jsonb_build_array('/assets/hospitals/northstar.jpg') WHERE id='northstar' AND images='[]'::jsonb;
