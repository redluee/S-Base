class JobError(Exception):
    permanent = False


class CorruptFile(JobError):
    permanent = True


class Stopped(JobError):
    pass
