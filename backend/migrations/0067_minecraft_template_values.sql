UPDATE mc_templates
SET propertiesJson = replace(replace(replace(replace(replace(propertiesJson,
  '\\:', ':'), '\\=', '='), '\\#', '#'), '\\!', '!'), '\\\\', '\\')
WHERE instr(propertiesJson, '\\') > 0;
