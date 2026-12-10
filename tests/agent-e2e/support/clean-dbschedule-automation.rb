# 清理指定证据文件对应的本地测试数据。仅接受本套件生成的名称和 UUID。
require 'json'
require 'yaml'
require 'open3'

config = YAML.load_file(ENV.fetch('E2E_LOCAL_DB_CONFIG')).fetch('mysql')
abort '仅支持本机 MySQL' unless config.fetch('host') == '127.0.0.1'
mysql = ['mysql', '-h', config['host'], '-P', config.fetch('port').to_s, '-u', config.fetch('username'), '-NB', 'pigxx_boot']
env = { 'MYSQL_PWD' => config.fetch('password').to_s }
ARGV.each do |path|
  proof = JSON.parse(File.read(path))
  id, name = proof.values_at('taskId', 'name')
  abort '无效测试数据标识' unless id.to_s.match?(/\A[0-9a-f-]{36}\z/) && name.to_s.match?(/\AAgentE2E-Job-\d+-automation\z/)
  scope = "tenant_id=1 AND name='#{name}' AND task_id='#{id}'"
  job = "task_name='pigx-job' AND task_instance='#{id}' AND picked=0 AND LOCATE('#{name}',task_data)>0"
  sql = <<~SQL
    START TRANSACTION;
    SELECT task_instance FROM pigx_job_scheduled_tasks WHERE #{job} FOR UPDATE;
    SELECT id,trigger_type,status FROM ai_automation_run WHERE #{scope} FOR UPDATE;
    SET @ready=(SELECT COUNT(*) FROM pigx_job_scheduled_tasks WHERE #{job})=1 AND
      (SELECT COUNT(*) FROM ai_automation_run WHERE #{scope} AND status IN ('WAITING','RUNNING'))=0;
    DELETE FROM ai_automation_run WHERE #{scope} AND @ready;
    DELETE FROM pigx_job_scheduled_tasks WHERE #{job} AND @ready;
    COMMIT;
    SELECT (SELECT COUNT(*) FROM pigx_job_scheduled_tasks WHERE task_instance='#{id}'),
      (SELECT COUNT(*) FROM ai_automation_run WHERE #{scope}),
      (SELECT COUNT(*) FROM pigx_job_log WHERE tenant_id=1 AND job_id='#{id}');
  SQL
  output, status = Open3.capture2e(env, *mysql, stdin_data: sql)
  puts output
  abort '仍有测试记录，请核对后再清理' unless status.success? && output.lines.last.to_s.strip == "0\t0\t0"
end
