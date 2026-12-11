CREATE UNIQUE INDEX uq_tickets_tenant_id ON tickets (tenant_id, id);
CREATE UNIQUE INDEX uq_users_tenant_id ON users (tenant_id, id);
CREATE UNIQUE INDEX uq_teams_tenant_id ON teams (tenant_id, id);

UPDATE tickets ticket
SET assigned_team_id = NULL
WHERE assigned_team_id IS NOT NULL
  AND (
      NOT EXISTS (
          SELECT 1 FROM teams team
          WHERE team.id = ticket.assigned_team_id
            AND team.tenant_id = ticket.tenant_id
      )
      OR (
          ticket.category IS NOT NULL
          AND NOT EXISTS (
              SELECT 1 FROM teams team
              WHERE team.id = ticket.assigned_team_id
                AND lower(team.category) = lower(ticket.category)
          )
      )
  );

UPDATE tickets ticket
SET assigned_agent_id = NULL
WHERE assigned_agent_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM users agent
      WHERE agent.id = ticket.assigned_agent_id
        AND agent.tenant_id = ticket.tenant_id
        AND lower(agent.role) = 'agent'
  );

UPDATE routing_rules rule
SET enabled = FALSE
WHERE NOT EXISTS (
    SELECT 1 FROM teams team
    WHERE team.id = rule.team_id
      AND team.tenant_id = rule.tenant_id
      AND lower(team.category) = lower(rule.category)
  );

UPDATE routing_rules
SET category = upper(trim(category)),
    priority = NULLIF(upper(trim(priority)), '')
WHERE category IS NOT NULL;

UPDATE routing_rules
SET enabled = FALSE
WHERE priority IS NOT NULL
  AND priority NOT IN ('P0', 'P1', 'P2', 'P3', 'P4');

WITH duplicate_rules AS (
    SELECT id,
           row_number() OVER (
               PARTITION BY tenant_id, lower(category), COALESCE(priority, '')
               ORDER BY created_at, id) AS rule_rank
    FROM routing_rules
    WHERE enabled = TRUE
)
UPDATE routing_rules rule
SET enabled = FALSE
FROM duplicate_rules duplicates
WHERE rule.id = duplicates.id
  AND duplicates.rule_rank > 1;

ALTER TABLE tickets
    ADD CONSTRAINT fk_tickets_created_by_tenant
        FOREIGN KEY (tenant_id, created_by)
        REFERENCES users (tenant_id, id) NOT VALID,
    ADD CONSTRAINT fk_tickets_assigned_team_tenant
        FOREIGN KEY (tenant_id, assigned_team_id)
        REFERENCES teams (tenant_id, id) NOT VALID,
    ADD CONSTRAINT fk_tickets_assigned_agent_tenant
        FOREIGN KEY (tenant_id, assigned_agent_id)
        REFERENCES users (tenant_id, id) NOT VALID;

ALTER TABLE routing_rules
    ADD CONSTRAINT fk_routing_rules_team_tenant
        FOREIGN KEY (tenant_id, team_id)
        REFERENCES teams (tenant_id, id) NOT VALID;

CREATE UNIQUE INDEX uq_routing_rules_tenant_category_priority
    ON routing_rules (tenant_id, lower(category), COALESCE(priority, ''))
    WHERE enabled = TRUE;
